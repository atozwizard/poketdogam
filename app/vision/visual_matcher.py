from __future__ import annotations

from array import array
from contextlib import closing
from io import BytesIO
from pathlib import Path
import json
import math
import sqlite3
from threading import Lock

from app.agents.pokedex_agent.tools.tool_local_dex import resolve_project_path
from app.dex.official_artwork import cry_url_for_pokemon, official_artwork_url
from app.config.settings import get_settings
from app.schemas.domain import ScanCandidate


MODEL_ID = "mediapipe-mobilenet-v3-small-float32"
# Primary center-crop fractions (full frame is always included separately).
# Wider + tighter squares improve open-search without grid/corner crops that
# inject false high cosine hits across the flat all-generation gallery.
_CENTER_CROP_FRACTIONS = (0.85, 0.68, 0.56, 0.42)
# Soft prior: alternate forms may look like other species; keep them searchable
# but prefer base forms when scores are nearly tied (PL-D1 ranking, 2026-12-09).
_NON_BASE_FORM_PENALTY = 0.01
# MobileNetV3 embeddings are strongly anisotropic (gallery mean norm ~0.61).
# Centering against the unsupervised gallery mean before cosine similarity
# removes hubness without using any generation hint or labels (PL-D1, 2026-12-09).
_MIN_CENTERING_ROWS = 32


class VisualDexMatcher:
    def __init__(
        self,
        *,
        db_path: str | Path | None = None,
        model_path: str | Path | None = None,
    ) -> None:
        settings = get_settings()
        self.db_path = resolve_project_path(str(db_path or settings.dex_sqlite_path))
        self.model_path = resolve_project_path(
            str(model_path or settings.visual_embedding_model_path)
        )
        self._embedder = None
        self._reference_cache: dict[str, list[sqlite3.Row]] = {}
        self._lock = Lock()
        self._cache_lock = Lock()

    def is_available(self) -> bool:
        if not self.db_path.exists() or not self.model_path.exists():
            return False
        try:
            with closing(sqlite3.connect(self.db_path)) as conn:
                row = conn.execute(
                    "select count(*) from visual_reference_embeddings where model_id = ?",
                    (MODEL_ID,),
                ).fetchone()
            return bool(row and int(row[0]) > 0)
        except sqlite3.Error:
            return False

    def reference_count(self) -> int:
        if not self.is_available():
            return 0
        with closing(sqlite3.connect(self.db_path)) as conn:
            return int(
                conn.execute(
                    "select count(*) from visual_reference_embeddings where model_id = ?",
                    (MODEL_ID,),
                ).fetchone()[0]
            )

    def match(
        self,
        image_bytes: bytes,
        *,
        top_k: int = 5,
        generation: int | None = None,
        include_physical: bool = True,
    ) -> list[ScanCandidate]:
        if not image_bytes or not self.is_available():
            return []
        try:
            ranked = self._rank_rows(
                image_bytes,
                top_k=top_k,
                generation=generation,
                include_physical=include_physical,
            )
        except (ImportError, RuntimeError, ValueError, OSError):
            return []
        return self._candidates_from_ranked(ranked)

    def match_with_diagnostics(
        self,
        image_bytes: bytes,
        *,
        top_k: int = 5,
        generation: int | None = None,
        include_physical: bool = True,
    ) -> tuple[list[ScanCandidate], list[dict[str, object]]]:
        if not image_bytes or not self.is_available():
            return [], []
        ranked = self._rank_rows(
            image_bytes,
            top_k=top_k,
            generation=generation,
            include_physical=include_physical,
        )
        return self._candidates_from_ranked(ranked), self._raw_rank_payload(ranked)

    def _candidates_from_ranked(
        self,
        ranked: list[tuple[float, sqlite3.Row]],
    ) -> list[ScanCandidate]:
        candidates: list[ScanCandidate] = []
        for similarity, row in ranked:
            confidence = _calibrate_similarity(similarity)
            if confidence < 0.08:
                continue
            candidates.append(
                ScanCandidate(
                    form_id=str(row["form_id"]),
                    pokemon_id=int(row["pokemon_id"]),
                    name_ko=str(row["name_ko"]),
                    name_en=str(row["name_en"]) if row["name_en"] else None,
                    form_name=str(row["form_name"]),
                    types=[
                        str(item)
                        for item in (row["type1"], row["type2"])
                        if item is not None and str(item)
                    ],
                    confidence=confidence,
                    visual_confidence=confidence,
                    matched_alias="derived_visual_embedding",
                    match_reason="visual_embedding",
                    evidence_sources=["visual_embedding"],
                    artwork_url=official_artwork_url(int(row["pokemon_id"]), str(row["form_name"])),
                    cry_url=cry_url_for_pokemon(int(row["pokemon_id"])),
                )
            )
        return candidates

    def raw_rank(
        self,
        image_bytes: bytes,
        *,
        top_k: int = 5,
        generation: int | None = None,
        include_physical: bool = True,
    ) -> list[dict[str, object]]:
        if not image_bytes or not self.is_available():
            return []
        ranked = self._rank_rows(
            image_bytes,
            top_k=top_k,
            generation=generation,
            include_physical=include_physical,
        )
        return self._raw_rank_payload(ranked)

    def _raw_rank_payload(
        self,
        ranked: list[tuple[float, sqlite3.Row]],
    ) -> list[dict[str, object]]:
        return [
            {
                "form_id": str(row["form_id"]),
                "pokemon_id": int(row["pokemon_id"]),
                "similarity": round(float(similarity), 6),
            }
            for similarity, row in ranked
        ]

    def _rank_rows(
        self,
        image_bytes: bytes,
        *,
        top_k: int,
        generation: int | None = None,
        include_physical: bool = True,
    ) -> list[tuple[float, sqlite3.Row]]:
        # Primary views only: full frame + center squares. Grid/corner crops
        # inject false high cosine hits in the flat all-generation gallery and
        # also dilute generation-scoped holdout ranking (PL-D1 ablation 2026-12-09).
        queries = self._embed_views(image_bytes, include_grid=False)
        if not queries:
            return []
        if generation is not None:
            return self._rank_rows_for_reference_set(
                queries,
                self._reference_rows(
                    generation=generation,
                    include_physical=include_physical,
                ),
                top_k=top_k,
            )
        # The product does not know the target generation before recognition.
        # Rank once against the same flat, all-generation reference set used by
        # the cross-generation benchmark. Splitting by generation and merging
        # the same cosine scores does not improve ranking and can misleadingly
        # suggest that a generation hint was used.
        return self._rank_rows_for_reference_set(
            queries,
            self._reference_rows(
                generation=None,
                include_physical=include_physical,
            ),
            top_k=top_k,
        )

    def _rank_rows_for_reference_set(
        self,
        queries: list[list[float]],
        rows: list[sqlite3.Row],
        *,
        top_k: int,
    ) -> list[tuple[float, sqlite3.Row]]:
        best_by_form: dict[str, tuple[float, sqlite3.Row]] = {}
        similarities = self._compute_row_similarities(queries, rows)
        for similarity, row in zip(similarities, rows):
            if similarity is None:
                continue
            # Ranking score may apply a mild non-base prior; raw similarity is
            # kept only for diagnostics via the stored row comparison below.
            ranking_score = _ranking_similarity(
                similarity,
                form_name=str(row["form_name"]),
            )
            current = best_by_form.get(str(row["form_id"]))
            if current is None or ranking_score > current[0]:
                best_by_form[str(row["form_id"])] = (ranking_score, row)
        # Collapse to one row per species so Top-K slots are not consumed by
        # multiple forms of the same Pokémon (matches certification `_rank`).
        ranked_forms = sorted(
            best_by_form.values(),
            key=lambda pair: (
                -pair[0],
                0 if str(pair[1]["form_name"]) == "base" else 1,
                int(pair[1]["pokemon_id"]),
                str(pair[1]["form_id"]),
            ),
        )
        best_by_species: dict[int, tuple[float, sqlite3.Row]] = {}
        for similarity, row in ranked_forms:
            pokemon_id = int(row["pokemon_id"])
            if pokemon_id not in best_by_species:
                best_by_species[pokemon_id] = (similarity, row)
        return list(best_by_species.values())[: max(1, top_k)]

    def _compute_row_similarities(
        self,
        queries: list[list[float]],
        rows: list[sqlite3.Row],
    ) -> list[float | None]:
        """레퍼런스 행 목록과 쿼리 뷰 임베딩 간의 최대 코사인 유사도를 계산한다.

        갤러리 크기가 `_MIN_CENTERING_ROWS` 이상이면 비지도 갤러리 평균 중심화 및
        L2 재정규화를 적용해 임베딩 이방성(hubness)을 제거한다.
        """
        if not rows or not queries:
            return [None] * len(rows)
        use_centering = len(rows) >= _MIN_CENTERING_ROWS
        try:
            import numpy as np
        except ImportError:
            np = None

        if np is not None:
            matrix_and_mean = self._get_or_build_numpy_gallery(
                rows,
                use_centering=use_centering,
            )
            if matrix_and_mean is not None:
                ref_matrix, gallery_mean = matrix_and_mean
                dim = ref_matrix.shape[1]
                compatible = [q for q in queries if len(q) == dim]
                if not compatible:
                    return [None] * len(rows)
                query_matrix = np.asarray(compatible, dtype=np.float32)
                if gallery_mean is not None:
                    query_matrix, _ = center_and_normalize_matrix(
                        query_matrix,
                        mean=gallery_mean,
                    )
                scores = (ref_matrix @ query_matrix.T).max(axis=1)
                return [float(score) for score in scores]

        # numpy가 없거나 차원이 혼재된 경우의 순수 파이썬 폴백 경로
        references: list[array] = []
        dims: set[int] = set()
        for row in rows:
            reference = array("f")
            reference.frombytes(row["embedding_blob"])
            references.append(reference)
            dims.add(len(reference))

        gallery_mean_list: list[float] | None = None
        if use_centering and len(dims) == 1:
            dim = next(iter(dims))
            if dim > 0:
                acc = [0.0] * dim
                for reference in references:
                    for idx, value in enumerate(reference):
                        acc[idx] += float(value)
                inv_n = 1.0 / len(references)
                gallery_mean_list = [value * inv_n for value in acc]

        results: list[float | None] = []
        centered_queries_cache: dict[int, list[list[float]]] = {}
        for reference in references:
            dim = len(reference)
            if dim not in centered_queries_cache:
                compatible = [q for q in queries if len(q) == dim]
                if gallery_mean_list is not None and len(gallery_mean_list) == dim:
                    compatible = [
                        center_and_normalize_vector(q, gallery_mean_list)
                        for q in compatible
                    ]
                centered_queries_cache[dim] = compatible
            compatible_queries = centered_queries_cache[dim]
            if not compatible_queries:
                results.append(None)
                continue
            ref_vec = (
                center_and_normalize_vector(reference, gallery_mean_list)
                if gallery_mean_list is not None and len(gallery_mean_list) == dim
                else reference
            )
            results.append(
                max(
                    sum(a * b for a, b in zip(query, ref_vec))
                    for query in compatible_queries
                )
            )
        return results

    def _get_or_build_numpy_gallery(
        self,
        rows: list[sqlite3.Row],
        *,
        use_centering: bool,
    ):
        """레퍼런스 행 목록을 numpy 행렬(및 평균 벡터)로 변환해 캐시한다."""
        import numpy as np

        cache_key = (id(rows), len(rows), use_centering)
        cache = getattr(self, "_numpy_gallery_cache", None)
        if cache is not None and cache[0] == cache_key:
            return cache[1]

        vectors = [
            np.frombuffer(row["embedding_blob"], dtype=np.float32)
            for row in rows
        ]
        dims = {len(vector) for vector in vectors}
        if len(dims) != 1 or next(iter(dims)) == 0:
            return None
        matrix = np.stack(vectors).astype(np.float32, copy=True)
        if use_centering:
            matrix, mean = center_and_normalize_matrix(matrix)
        else:
            mean = None
        result = (matrix, mean)
        try:
            self._numpy_gallery_cache = (cache_key, result)
        except AttributeError:
            pass
        return result

    def _embed_views(
        self,
        image_bytes: bytes,
        *,
        include_grid: bool = False,
    ) -> list[list[float]]:
        try:
            import mediapipe as mp
            import numpy as np
            from PIL import Image
        except ImportError as exc:
            raise ImportError("Install the vision extra to enable visual matching") from exc

        with Image.open(BytesIO(image_bytes)) as image:
            rgb = image.convert("RGB")
            rgb.thumbnail((1024, 1024), Image.Resampling.LANCZOS)
            views = [rgb, *_center_square_views(rgb)]
            if include_grid:
                views.extend(_grid_square_views(rgb))

        embeddings: list[list[float]] = []
        with self._lock:
            if self._embedder is None:
                options = mp.tasks.vision.ImageEmbedderOptions(
                    base_options=mp.tasks.BaseOptions(model_asset_path=str(self.model_path)),
                    running_mode=mp.tasks.vision.RunningMode.IMAGE,
                    l2_normalize=True,
                    quantize=False,
                )
                self._embedder = mp.tasks.vision.ImageEmbedder.create_from_options(options)
            for view in views:
                mp_image = mp.Image(
                    image_format=mp.ImageFormat.SRGB,
                    data=np.asarray(view),
                )
                result = self._embedder.embed(mp_image)
                if not result.embeddings:
                    continue
                values = [float(item) for item in result.embeddings[0].embedding]
                norm = math.sqrt(sum(value * value for value in values))
                if norm > 0:
                    embeddings.append([value / norm for value in values])
        return embeddings

    def _reference_rows(
        self,
        *,
        generation: int | None = None,
        include_physical: bool = True,
    ) -> list[sqlite3.Row]:
        try:
            stat = self.db_path.stat()
        except OSError:
            return []
        db_fingerprint = (stat.st_dev, stat.st_ino, stat.st_size, stat.st_mtime_ns)
        cache_key = (
            f"{'all' if generation is None else generation}:phys={include_physical}:"
            f"db={db_fingerprint}"
        )
        with self._cache_lock:
            cached = self._reference_cache.get(cache_key)
        if cached is not None:
            return cached
        physical_filter = "" if include_physical else " and v.reference_kind != 'open_license_field_photo_derived'"
        with closing(sqlite3.connect(self.db_path)) as conn:
            conn.row_factory = sqlite3.Row
            if generation is None:
                rows = conn.execute(
                    f"""
                    select
                        v.form_id,
                        v.embedding_blob,
                        f.pokemon_id,
                        f.form_name,
                        f.type1,
                        f.type2,
                        s.name_ko,
                        s.name_en
                    from visual_reference_embeddings v
                    join pokemon_forms f on f.form_id = v.form_id
                    join pokemon_species s on s.pokemon_id = f.pokemon_id
                    where v.model_id = ?{physical_filter}
                    """,
                    (MODEL_ID,),
                ).fetchall()
            else:
                rows = conn.execute(
                    f"""
                    select
                        v.form_id,
                        v.embedding_blob,
                        f.pokemon_id,
                        f.form_name,
                        f.type1,
                        f.type2,
                        s.name_ko,
                        s.name_en
                    from visual_reference_embeddings v
                    join pokemon_forms f on f.form_id = v.form_id
                    join pokemon_species s on s.pokemon_id = f.pokemon_id
                    where v.model_id = ? and s.generation = ?{physical_filter}
                    """,
                    (MODEL_ID, generation),
                ).fetchall()
        with self._cache_lock:
            try:
                current = self.db_path.stat()
                current_fingerprint = (
                    current.st_dev,
                    current.st_ino,
                    current.st_size,
                    current.st_mtime_ns,
                )
            except OSError:
                return rows
            if current_fingerprint != db_fingerprint:
                # The atomic publisher replaced the Dex while this request was
                # loading. These rows are valid for the in-flight request but
                # must never poison the cache for the new artifact.
                return rows
            self._reference_cache = {cache_key: rows}
            return rows

    def _embed(self, image_bytes: bytes) -> list[float]:
        embeddings = self._embed_views(image_bytes)
        return embeddings[0] if embeddings else []


def _center_square_views(image) -> list[object]:
    """가운데 정사각 크롭 뷰를 만든다(모서리 grid 제외)."""
    size = min(image.width, image.height)
    views: list[object] = []
    for fraction in _CENTER_CROP_FRACTIONS:
        side = max(1, int(size * fraction))
        left = max(0, (image.width - side) // 2)
        top = max(0, (image.height - side) // 2)
        views.append(image.crop((left, top, left + side, top + side)))
    return views


def _ranking_similarity(similarity: float, *, form_name: str) -> float:
    """코사인 유사도에 form prior를 반영한 랭킹 점수를 반환한다."""
    if form_name == "base":
        return float(similarity)
    return float(similarity) - _NON_BASE_FORM_PENALTY


def center_and_normalize_vector(
    vector,
    mean: list[float],
) -> list[float]:
    """단일 임베딩 벡터에서 갤러리 평균을 빼고 L2 재정규화한다."""
    centered = [float(a) - float(b) for a, b in zip(vector, mean)]
    norm = math.sqrt(sum(value * value for value in centered))
    if norm <= 1e-8:
        return [float(value) for value in vector]
    return [value / norm for value in centered]


def center_and_normalize_matrix(matrix, *, mean=None):
    """임베딩 행렬에서 갤러리 평균 벡터를 빼고 행별 L2 재정규화를 수행한다.

    입력:
        matrix: shape `(N, D)`의 float32 numpy 배열.
        mean: 사전 계산된 shape `(1, D)` 또는 `(D,)` 평균 벡터. None이면 `matrix` 평균을 사용한다.
    반환:
        `(centered_normalized_matrix, mean_vector)` 튜플.
    """
    import numpy as np

    arr = np.asarray(matrix, dtype=np.float32)
    if mean is None:
        mean_vec = arr.mean(axis=0, keepdims=True).astype(np.float32)
    else:
        mean_vec = np.asarray(mean, dtype=np.float32).reshape(1, -1)
    centered = arr - mean_vec
    norms = np.linalg.norm(centered, axis=-1, keepdims=True)
    safe_norms = np.where(norms > 1e-8, norms, 1.0)
    normalized = np.where(norms > 1e-8, centered / safe_norms, arr)
    return normalized.astype(np.float32, copy=False), mean_vec


def _grid_square_views(image) -> list[object]:
    views: list[object] = []
    shortest = min(image.width, image.height)
    seen_boxes: set[tuple[int, int, int, int]] = set()
    for fraction in (0.50, 0.32):
        side = max(1, int(shortest * fraction))
        max_left = max(0, image.width - side)
        max_top = max(0, image.height - side)
        for top_ratio in (0.0, 0.5, 1.0):
            for left_ratio in (0.0, 0.5, 1.0):
                left = int(max_left * left_ratio)
                top = int(max_top * top_ratio)
                box = (left, top, left + side, top + side)
                if box not in seen_boxes:
                    seen_boxes.add(box)
                    views.append(image.crop(box))
    return views


def _calibrate_similarity(similarity: float) -> float:
    # Cosine similarity is a ranking signal, not a calibrated probability.
    return round(min(1.0, max(0.0, (similarity + 1.0) / 2.0)), 4)


_VISUAL_MATCHER: VisualDexMatcher | None = None
_VISUAL_MATCHER_LOCK = Lock()


def get_visual_matcher() -> VisualDexMatcher:
    global _VISUAL_MATCHER
    if _VISUAL_MATCHER is None:
        with _VISUAL_MATCHER_LOCK:
            if _VISUAL_MATCHER is None:
                _VISUAL_MATCHER = VisualDexMatcher()
    return _VISUAL_MATCHER


def visual_runtime_status() -> dict[str, object]:
    matcher = get_visual_matcher()
    generations: set[int] = set()
    gen1_forms = 0
    if matcher.is_available():
        with closing(sqlite3.connect(matcher.db_path)) as conn:
            generations = {
                int(row[0])
                for row in conn.execute(
                    "select distinct generation_scope from visual_reference_embeddings where model_id = ?",
                    (MODEL_ID,),
                )
            }
            gen1_forms = int(
                conn.execute(
                    """
                    select count(distinct v.form_id)
                    from visual_reference_embeddings v
                    join pokemon_forms f on f.form_id = v.form_id
                    join pokemon_species s on s.pokemon_id = f.pokemon_id
                    where v.model_id = ? and s.generation = 1
                    """,
                    (MODEL_ID,),
                ).fetchone()[0]
            )
    if generations == {1}:
        scope = "generation_1_all_forms"
    elif generations:
        scope = "all_generations_all_forms"
    else:
        scope = "unavailable"
    return {
        "engine": MODEL_ID,
        "available": matcher.is_available(),
        "reference_count": matcher.reference_count(),
        "gen1_form_count": gen1_forms,
        "scope": scope,
        "scan_default_generation": None,
        "generation_scopes": sorted(generations),
        "recognition_evidence": _recognition_evidence(matcher.db_path),
    }


def _recognition_evidence(db_path: Path) -> dict[str, object]:
    vision_dir = db_path.parent / "vision"
    universal = _read_json_object(vision_dir / "universal_recognition_cert.json")
    field = _read_json_object(vision_dir / "field_benchmark.json")
    field_scope = field.get("scope") if isinstance(field.get("scope"), dict) else {}
    field_aggregate = (
        field.get("aggregate") if isinstance(field.get("aggregate"), dict) else {}
    )
    product_recall = float(
        universal.get("product_open_search_species_recall_at_3")
        or universal.get("cross_generation_species_recall_at_3")
        or 0.0
    )
    generation_aided_recall = float(
        universal.get("generation_scoped_lab_species_recall_at_3")
        or universal.get("species_recall_at_3")
        or 0.0
    )
    return {
        "product_open_search": {
            "species_recall_at_3": product_recall,
            "certified": bool(universal.get("certified")) and product_recall >= 0.90,
            "generation_hint_used": False,
        },
        "generation_aided_lab": {
            "species_recall_at_3": generation_aided_recall,
            "generation_hint_used": True,
            "product_claimable": False,
        },
        "field_pilot": {
            "species_recall_at_3": float(
                field_aggregate.get("fused_species_recall_at_3") or 0.0
            ),
            "species": int(field_scope.get("covered_species_count") or 0),
            "samples": int(field_scope.get("sample_count") or 0),
            "creators": int(field_scope.get("covered_creator_count") or 0),
            "generation_wide_claimable": bool(
                field.get("generation_wide_90_percent_claimable")
            ),
        },
        "official_media_in_product_ui": False,
    }


def _read_json_object(path: Path) -> dict[str, object]:
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return {}
    return payload if isinstance(payload, dict) else {}
