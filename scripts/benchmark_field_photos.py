from __future__ import annotations

from array import array
from collections import defaultdict
import argparse
import json
from pathlib import Path
import statistics
import sys
import time


PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from app.agents.pokedex_agent.tools.tool_local_dex import LocalDexStore
from app.agents.pokedex_agent.tools.tool_ocr_ondevice import extract_ondevice_text
from app.dex.official_artwork import official_artwork_url
from app.schemas.domain import ScanCandidate
from app.vision.fusion import fuse_candidates
from app.vision.visual_matcher import VisualDexMatcher, center_and_normalize_matrix

TARGET_RECALL_AT_3 = 0.90
# 카드·스크린샷만 OCR fusion을 허용한다. 피규어/인형 OCR은 가격표·잡음이
# 포켓몬 이름으로 오매칭되어 physical 후보를 덮어쓴다(2026-12-09 진단).
TEXT_OCR_OBJECT_KINDS = frozenset({"card", "user_screenshot"})
REFERENCE_MODES = ("sprite_only", "physical_loo", "hybrid_loo")
# 하이브리드 갤러리에서 필드 참조가 인게임과 비슷한 유사도일 때 실물 쪽을 우선한다.
# plush 27건 중 동종 필드 피어는 9건뿐이라, 피어가 없을 때 인게임 폴백이 핵심이다.
_FIELD_SOURCE_RANK_BONUS = 0.04
_MIN_CENTERING_ROWS = 32
# figure_or_toy는 동종 필드 피어가 많아 인게임 합치면 Top-3이 소폭 하락한다.
# plush만 하이브리드 병합을 켠다(2026-12-17 벤치: plush 0.07→0.22).
_HYBRID_OBJECT_KINDS = frozenset({"plush"})


def benchmark_field_photos(
    *,
    db_path: Path,
    model_path: Path,
    manifest_path: Path,
    output_path: Path,
    reference_mode: str = "sprite_only",
    ocr_object_kinds: frozenset[str] | None = None,
    object_kinds: frozenset[str] | None = None,
    limit: int | None = None,
) -> dict[str, object]:
    """필드 파일럿 벤치마크를 실행한다.

    reference_mode:
      - sprite_only: 기존 제품 경로. 인게임 스프라이트 임베딩만 비교(필드 참조 제외).
      - physical_loo: 오픈 라이선스 필드 사진 간 leave-one-out. 동일 샘플 자기참조 없음.
      - hybrid_loo: 필드 LOO ∪ 인게임 derived. 동종 실물 참조가 있으면 점수 보너스로 우선.
    ocr_object_kinds가 주어지면 해당 object_kind에서만 OCR fusion을 켠다.
    object_kinds가 주어지면 해당 종류 샘플만 평가한다(부분 벤치).
    """
    if reference_mode not in REFERENCE_MODES:
        raise ValueError(f"unsupported reference_mode: {reference_mode}")

    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    items = [
        item
        for item in (manifest.get("items") or [])
        if item.get("benchmark_eligible") is True
    ]
    if object_kinds is not None:
        items = [item for item in items if str(item.get("object_kind")) in object_kinds]
    if limit is not None and limit > 0:
        items = items[:limit]
    if not items:
        raise ValueError("field manifest has no benchmark-eligible items")

    matcher = VisualDexMatcher(db_path=db_path, model_path=model_path)
    store = LocalDexStore(db_path)
    species_meta = _species_meta(db_path)

    prepared_field: _PreparedLooGallery | None = None
    prepared_in_game: _PreparedLooGallery | None = None
    if reference_mode in {"physical_loo", "hybrid_loo"}:
        # 하이브리드도 LOO 필드는 전체 eligible 집합으로 만든다(필터·limit과 무관).
        all_eligible = [
            item
            for item in (manifest.get("items") or [])
            if item.get("benchmark_eligible") is True
        ]
        field_gallery = _build_physical_loo_gallery(matcher, all_eligible)
        prepared_field = _PreparedLooGallery.from_gallery(
            field_gallery,
            prefer_field_source=False,
            default_source="field",
        )
        if reference_mode == "hybrid_loo":
            in_game = _load_in_game_gallery(matcher)
            prepared_in_game = _PreparedLooGallery.from_gallery(
                in_game,
                prefer_field_source=False,
                default_source="in_game",
            )
            print(
                f"hybrid LOO gallery ready: "
                f"{len(field_gallery)} field + {len(in_game)} in-game "
                f"(separate mean-centering)",
                file=sys.stderr,
            )
        else:
            print(
                f"physical LOO gallery ready: {len(field_gallery)} embeddings",
                file=sys.stderr,
            )

    cases: list[dict[str, object]] = []
    latencies_ms: list[float] = []
    for index, item in enumerate(items, start=1):
        image_path = PROJECT_ROOT / str(item["local_path"])
        image_bytes = image_path.read_bytes()
        object_kind = str(item["object_kind"])
        started = time.perf_counter()

        if reference_mode in {"physical_loo", "hybrid_loo"}:
            assert prepared_field is not None
            probe_vector = _embed_primary(matcher, image_bytes)
            probe_id = str(item["source_id"])[:12]
            use_hybrid_merge = (
                reference_mode == "hybrid_loo"
                and object_kind in _HYBRID_OBJECT_KINDS
            )
            if use_hybrid_merge:
                assert prepared_in_game is not None
                visual, raw_visual = _match_hybrid_loo(
                    probe_sample_id=probe_id,
                    probe_vector=probe_vector,
                    field_gallery=prepared_field,
                    in_game_gallery=prepared_in_game,
                    species_meta=species_meta,
                    top_k=5,
                )
            else:
                visual, raw_visual = prepared_field.match(
                    probe_sample_id=probe_id,
                    probe_vector=probe_vector,
                    species_meta=species_meta,
                    top_k=5,
                )
        else:
            visual, raw_visual = matcher.match_with_diagnostics(
                image_bytes,
                top_k=5,
                include_physical=False,
            )

        use_ocr = ocr_object_kinds is None or object_kind in ocr_object_kinds
        if use_ocr:
            ocr = extract_ondevice_text(
                image_bytes,
                image_path.name,
                "image/jpeg",
            )
            ocr_candidates = store.match_name(str(ocr.get("text") or ""), top_k=5)
            ocr_engine = str(ocr.get("engine") or "unknown")
            ocr_character_count = len(str(ocr.get("text") or ""))
        else:
            ocr_candidates = []
            ocr_engine = "skipped_object_kind_routing"
            ocr_character_count = 0

        fused = fuse_candidates(ocr_candidates, visual, top_k=3)
        elapsed_ms = (time.perf_counter() - started) * 1000
        latencies_ms.append(elapsed_ms)

        expected_id = int(item["expected_pokemon_id"])
        visual_ids = _unique_species_ids(visual, limit=3)
        raw_visual_ids = _unique_raw_species_ids(raw_visual, limit=3)
        fused_ids = _unique_species_ids(fused, limit=3)
        cases.append(
            {
                "sample_id": str(item["source_id"])[:12],
                "expected_pokemon_id": expected_id,
                "object_kind": object_kind,
                "creator_key": _creator_key(str(item["source_creator"])),
                "visual_top1": bool(visual_ids and visual_ids[0] == expected_id),
                "visual_top3": expected_id in visual_ids,
                "raw_visual_top1": bool(
                    raw_visual_ids and raw_visual_ids[0] == expected_id
                ),
                "raw_visual_top3": expected_id in raw_visual_ids,
                "fused_top1": bool(fused_ids and fused_ids[0] == expected_id),
                "fused_top3": expected_id in fused_ids,
                "visual_candidate_ids": visual_ids,
                "raw_visual_candidate_ids": raw_visual_ids,
                "raw_visual_similarities": [
                    float(candidate["similarity"]) for candidate in raw_visual[:3]
                ],
                "fused_candidate_ids": fused_ids,
                "ocr_engine": ocr_engine,
                "ocr_character_count": ocr_character_count,
                "ocr_applied": use_ocr,
                "latency_ms": round(elapsed_ms, 2),
            }
        )
        if index % 10 == 0 or index == len(items):
            print(f"field benchmark {index}/{len(items)}", file=sys.stderr)

    result = _summarize(
        cases,
        manifest=manifest,
        latencies_ms=latencies_ms,
        reference_mode=reference_mode,
        ocr_object_kinds=ocr_object_kinds,
        object_kinds=object_kinds,
    )
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(
        json.dumps(result, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    return result


def _embed_primary(matcher: VisualDexMatcher, image_bytes: bytes) -> list[float]:
    vectors = matcher._embed_views(image_bytes, include_grid=False)
    if not vectors:
        raise ValueError("failed to embed field photo")
    return vectors[0]


def _build_physical_loo_gallery(
    matcher: VisualDexMatcher,
    items: list[dict[str, object]],
) -> list[dict[str, object]]:
    gallery: list[dict[str, object]] = []
    for index, item in enumerate(items, start=1):
        image_bytes = (PROJECT_ROOT / str(item["local_path"])).read_bytes()
        vector = _embed_primary(matcher, image_bytes)
        gallery.append(
            {
                "sample_id": str(item["source_id"])[:12],
                "pokemon_id": int(item["expected_pokemon_id"]),
                "vector": vector,
                "source": "field",
            }
        )
        if index % 25 == 0 or index == len(items):
            print(f"LOO embed {index}/{len(items)}", file=sys.stderr)
    return gallery


def _load_in_game_gallery(matcher: VisualDexMatcher) -> list[dict[str, object]]:
    """제품 경로와 같은 인게임 derived 임베딩을 하이브리드 갤러리에 합친다."""
    rows = matcher._reference_rows(generation=None, include_physical=False)
    gallery: list[dict[str, object]] = []
    for row in rows:
        reference = array("f")
        reference.frombytes(row["embedding_blob"])
        gallery.append(
            {
                "sample_id": f"ingame:{row['form_id']}",
                "pokemon_id": int(row["pokemon_id"]),
                "vector": [float(value) for value in reference],
                "source": "in_game",
                "form_id": str(row["form_id"]),
                "form_name": str(row["form_name"]),
            }
        )
    return gallery


class _PreparedLooGallery:
    """단일 출처 갤러리를 한 번 중심화해 두고 프로브마다 빠르게 매칭한다.

    프로브 자기참조만 마스크로 제외한다. 평균은 해당 출처 갤러리 기준으로 고정한다
    (필드 1건 제외가 평균에 미치는 영향은 무시한다).
    """

    def __init__(
        self,
        *,
        sample_ids: list[str],
        pokemon_ids: list[int],
        sources: list[str],
        matrix,
        gallery_mean,
        default_source: str,
    ) -> None:
        self.sample_ids = sample_ids
        self.pokemon_ids = pokemon_ids
        self.sources = sources
        self.matrix = matrix
        self.gallery_mean = gallery_mean
        self.default_source = default_source

    @classmethod
    def from_gallery(
        cls,
        gallery: list[dict[str, object]],
        *,
        prefer_field_source: bool = False,
        default_source: str = "field",
    ) -> "_PreparedLooGallery":
        del prefer_field_source  # 하이브리드는 출처별 갤러리 병합에서 보너스를 준다.
        import numpy as np

        sample_ids = [str(ref.get("sample_id") or "") for ref in gallery]
        pokemon_ids = [int(ref["pokemon_id"]) for ref in gallery]
        sources = [str(ref.get("source") or default_source) for ref in gallery]
        matrix = np.asarray(
            [list(ref["vector"]) for ref in gallery],  # type: ignore[arg-type]
            dtype=np.float32,
        )
        gallery_mean = None
        if len(gallery) >= _MIN_CENTERING_ROWS:
            matrix, gallery_mean = center_and_normalize_matrix(matrix)
        else:
            norms = np.linalg.norm(matrix, axis=-1, keepdims=True)
            matrix = matrix / np.where(norms > 1e-8, norms, 1.0)
        return cls(
            sample_ids=sample_ids,
            pokemon_ids=pokemon_ids,
            sources=sources,
            matrix=matrix,
            gallery_mean=gallery_mean,
            default_source=default_source,
        )

    def best_by_species(
        self,
        *,
        probe_sample_id: str,
        probe_vector: list[float],
        rank_bonus: float = 0.0,
    ) -> dict[int, tuple[float, str, float]]:
        """종별 최고 `(ranking_score, source, raw_similarity)`를 반환한다."""
        import numpy as np

        query = np.asarray([probe_vector], dtype=np.float32)
        if self.gallery_mean is not None:
            query, _ = center_and_normalize_matrix(query, mean=self.gallery_mean)
        else:
            qn = float(np.linalg.norm(query))
            if qn > 1e-8:
                query = query / qn
        similarities = (self.matrix @ query.T).reshape(-1)

        best_by_species: dict[int, tuple[float, str, float]] = {}
        for index, raw_similarity in enumerate(similarities):
            if self.sample_ids[index] == probe_sample_id:
                continue
            source = self.sources[index]
            ranking_score = float(raw_similarity) + float(rank_bonus)
            pokemon_id = self.pokemon_ids[index]
            current = best_by_species.get(pokemon_id)
            if current is None or ranking_score > current[0]:
                best_by_species[pokemon_id] = (
                    ranking_score,
                    source,
                    float(raw_similarity),
                )
        return best_by_species

    def match(
        self,
        *,
        probe_sample_id: str,
        probe_vector: list[float] | None,
        species_meta: dict[int, dict[str, object]],
        top_k: int,
    ) -> tuple[list[ScanCandidate], list[dict[str, object]]]:
        if not probe_vector:
            return [], []
        best = self.best_by_species(
            probe_sample_id=probe_sample_id,
            probe_vector=probe_vector,
        )
        return _candidates_from_species_scores(
            best,
            species_meta=species_meta,
            top_k=top_k,
            hybrid=False,
        )


def _match_hybrid_loo(
    *,
    probe_sample_id: str,
    probe_vector: list[float] | None,
    field_gallery: _PreparedLooGallery,
    in_game_gallery: _PreparedLooGallery,
    species_meta: dict[int, dict[str, object]],
    top_k: int,
) -> tuple[list[ScanCandidate], list[dict[str, object]]]:
    """필드·인게임을 각자 중심화한 뒤 종 단위로 병합한다.

    필드 점수에 `_FIELD_SOURCE_RANK_BONUS`를 더해 동종 실물 참조가 있으면 우선한다.
    """
    if not probe_vector:
        return [], []
    field_best = field_gallery.best_by_species(
        probe_sample_id=probe_sample_id,
        probe_vector=probe_vector,
        rank_bonus=_FIELD_SOURCE_RANK_BONUS,
    )
    in_game_best = in_game_gallery.best_by_species(
        probe_sample_id=probe_sample_id,
        probe_vector=probe_vector,
        rank_bonus=0.0,
    )
    merged: dict[int, tuple[float, str, float]] = dict(in_game_best)
    for pokemon_id, score in field_best.items():
        current = merged.get(pokemon_id)
        if current is None or score[0] > current[0]:
            merged[pokemon_id] = score
    return _candidates_from_species_scores(
        merged,
        species_meta=species_meta,
        top_k=top_k,
        hybrid=True,
    )


def _candidates_from_species_scores(
    best_by_species: dict[int, tuple[float, str, float]],
    *,
    species_meta: dict[int, dict[str, object]],
    top_k: int,
    hybrid: bool,
) -> tuple[list[ScanCandidate], list[dict[str, object]]]:
    ranked = sorted(
        best_by_species.items(),
        key=lambda item: (-item[1][0], 0 if item[1][1] == "field" else 1, item[0]),
    )
    visual: list[ScanCandidate] = []
    raw: list[dict[str, object]] = []
    for pokemon_id, (ranking_score, source, raw_similarity) in ranked[: max(1, top_k)]:
        meta = species_meta.get(pokemon_id) or {}
        form_id = str(meta.get("form_id") or f"species-{pokemon_id}")
        confidence = _calibrate_loo_similarity(raw_similarity)
        if source == "field":
            alias = "physical_loo_field_embedding"
            reason = (
                "hybrid_loo_field_preferred" if hybrid else "physical_loo_visual_embedding"
            )
        else:
            alias = "hybrid_loo_in_game_embedding"
            reason = "hybrid_loo_in_game_visual_embedding"
        visual.append(
            ScanCandidate(
                form_id=form_id,
                pokemon_id=pokemon_id,
                name_ko=str(meta.get("name_ko") or form_id),
                name_en=str(meta["name_en"]) if meta.get("name_en") else None,
                form_name=str(meta.get("form_name") or "base"),
                types=[
                    str(item)
                    for item in (meta.get("type1"), meta.get("type2"))
                    if item is not None and str(item)
                ],
                confidence=confidence,
                visual_confidence=confidence,
                matched_alias=alias,
                match_reason=reason,
                evidence_sources=["visual_embedding"],
                artwork_url=official_artwork_url(
                    pokemon_id, str(meta.get("form_name") or "base")
                ),
            )
        )
        raw.append(
            {
                "form_id": form_id,
                "pokemon_id": pokemon_id,
                "similarity": round(float(raw_similarity), 6),
                "ranking_score": round(float(ranking_score), 6),
                "source": source,
            }
        )
    return visual, raw


def _calibrate_loo_similarity(similarity: float) -> float:
    """필드-필드 cosine을 0~1 confidence로 압축한다."""
    # 실물 LOO 유사도는 보통 0.4~0.9 부근이다. 너무 낮으면 fusion에서 탈락한다.
    # 중심화 후 유사도도 같은 구간으로 압축한다.
    stretched = (float(similarity) - 0.25) / 0.55
    return max(0.08, min(0.99, stretched))


def _species_meta(db_path: Path) -> dict[int, dict[str, object]]:
    import sqlite3
    from contextlib import closing

    with closing(sqlite3.connect(db_path)) as conn:
        rows = conn.execute(
            """
            select
                s.pokemon_id,
                f.form_id,
                f.form_name,
                f.type1,
                f.type2,
                s.name_ko,
                s.name_en
            from pokemon_species s
            join pokemon_forms f on f.pokemon_id = s.pokemon_id
            where f.form_name = 'base'
            """
        ).fetchall()
    return {
        int(row[0]): {
            "form_id": str(row[1]),
            "form_name": str(row[2]),
            "type1": row[3],
            "type2": row[4],
            "name_ko": str(row[5]),
            "name_en": row[6],
        }
        for row in rows
    }


def _unique_species_ids(candidates, *, limit: int) -> list[int]:
    result: list[int] = []
    for candidate in candidates:
        pokemon_id = int(candidate.pokemon_id or 0)
        if pokemon_id and pokemon_id not in result:
            result.append(pokemon_id)
        if len(result) >= limit:
            break
    return result


def _unique_raw_species_ids(
    candidates: list[dict[str, object]],
    *,
    limit: int,
) -> list[int]:
    result: list[int] = []
    for candidate in candidates:
        pokemon_id = int(candidate["pokemon_id"])
        if pokemon_id not in result:
            result.append(pokemon_id)
        if len(result) >= limit:
            break
    return result


def _creator_key(creator: str) -> str:
    import hashlib

    return hashlib.sha256(creator.encode("utf-8")).hexdigest()[:12]


def _summarize(
    cases: list[dict[str, object]],
    *,
    manifest: dict[str, object],
    latencies_ms: list[float],
    reference_mode: str,
    ocr_object_kinds: frozenset[str] | None,
    object_kinds: frozenset[str] | None = None,
) -> dict[str, object]:
    by_kind: dict[str, list[dict[str, object]]] = defaultdict(list)
    by_creator: dict[str, list[dict[str, object]]] = defaultdict(list)
    for case in cases:
        by_kind[str(case["object_kind"])].append(case)
        by_creator[str(case["creator_key"])].append(case)

    aggregate = _metrics(cases)
    species_ids = {int(case["expected_pokemon_id"]) for case in cases}
    species_count = len(species_ids)
    # 사진은 전 세대에서 모으므로 1세대 기준은 1~151번만 세어 비교한다.
    generation_1_species_count = sum(1 <= species_id <= 151 for species_id in species_ids)
    creator_count = len(by_creator)
    sample_target_met = float(aggregate["fused_species_recall_at_3"]) >= TARGET_RECALL_AT_3
    generation_wide_claimable = (
        sample_target_met
        and generation_1_species_count == 151
        and creator_count >= 30
        and len(cases) >= 453
    )
    sorted_latency = sorted(latencies_ms)
    p95_index = max(0, min(len(sorted_latency) - 1, int(len(sorted_latency) * 0.95) - 1))
    failures = [
        {
            "sample_id": case["sample_id"],
            "expected_pokemon_id": case["expected_pokemon_id"],
            "object_kind": case["object_kind"],
            "visual_candidate_ids": case["visual_candidate_ids"],
            "raw_visual_candidate_ids": case["raw_visual_candidate_ids"],
            "fused_candidate_ids": case["fused_candidate_ids"],
        }
        for case in cases
        if not case["fused_top3"]
    ][:50]
    if reference_mode == "hybrid_loo":
        interpretation = (
            "hybrid_loo: field leave-one-out for all kinds; plush additionally "
            "UNION in-game derived (separate mean-centering + field rank bonus). "
            "Figure keeps field-only LOO because same-species merch peers are denser. "
            "Does not claim Generation-wide 90% until coverage gates are met."
        )
    elif reference_mode == "physical_loo":
        interpretation = (
            "physical_loo + text-kind OCR routing. Leave-one-out field prototypes "
            "estimate merch-to-merch recall; this does not claim Generation-wide 90% "
            "until species/creator/sample gates are met. sprite_only remains available "
            "via --reference-mode sprite_only. hybrid_loo adds in-game fallback."
        )
    else:
        interpretation = (
            "sprite_only path compares field photos to in-game sprite embeddings "
            "(include_physical=False). Near-zero visual recall is expected domain shift; "
            "use --reference-mode physical_loo or hybrid_loo for the merch accuracy lever. "
            "Results are dominated by one creator and cannot establish Generation 1 "
            "field accuracy until coverage gates are met."
        )
    return {
        "schema_version": 1,
        "benchmark": "open_license_user_photography_field_pilot",
        "created_at": _utc_timestamp(),
        "reference_mode": reference_mode,
        "ocr_object_kinds": (
            sorted(ocr_object_kinds) if ocr_object_kinds is not None else None
        ),
        "filtered_object_kinds": (
            sorted(object_kinds) if object_kinds is not None else None
        ),
        "scope": {
            "sample_count": len(cases),
            "covered_species_count": species_count,
            "covered_generation_1_species_count": generation_1_species_count,
            "covered_creator_count": creator_count,
            "generation_1_species_target": 151,
            "raw_media_committed": False,
            "license_verified_for_every_sample": all(
                bool((item.get("license_review") or {}).get("verified"))
                for item in manifest["items"]
                if item.get("benchmark_eligible") is True
            ),
        },
        "target": {
            "metric": "fused_species_recall_at_3",
            "minimum": TARGET_RECALL_AT_3,
            "generation_wide_minimum_scope": {
                "species": 151,
                "creators": 30,
                "samples": 453,
            },
        },
        "aggregate": aggregate,
        "by_object_kind": {
            kind: _metrics(kind_items)
            for kind, kind_items in sorted(by_kind.items())
        },
        "by_creator": {
            creator: _metrics(creator_items)
            for creator, creator_items in sorted(by_creator.items())
        },
        "latency_ms": {
            "mean": round(statistics.mean(latencies_ms), 2) if latencies_ms else 0.0,
            "p95": round(sorted_latency[p95_index], 2) if sorted_latency else 0.0,
        },
        "sample_recall_target_met": sample_target_met,
        "generation_wide_90_percent_claimable": generation_wide_claimable,
        "failure_count": len([case for case in cases if not case["fused_top3"]]),
        "failure_samples": failures,
        "interpretation": interpretation,
    }


def _metrics(items: list[dict[str, object]]) -> dict[str, object]:
    return {
        "sample_count": len(items),
        "visual_species_recall_at_1": _ratio(items, "visual_top1"),
        "visual_species_recall_at_3": _ratio(items, "visual_top3"),
        "raw_visual_species_recall_at_1": _ratio(items, "raw_visual_top1"),
        "raw_visual_species_recall_at_3": _ratio(items, "raw_visual_top3"),
        "fused_species_recall_at_1": _ratio(items, "fused_top1"),
        "fused_species_recall_at_3": _ratio(items, "fused_top3"),
    }


def _ratio(items: list[dict[str, object]], key: str) -> float:
    if not items:
        return 0.0
    return round(sum(bool(item[key]) for item in items) / len(items), 4)


def _utc_timestamp() -> str:
    from datetime import datetime, timezone

    return datetime.now(timezone.utc).replace(microsecond=0).isoformat()


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--db-path", default="data/dex.sqlite")
    parser.add_argument("--model-path", default="data/vision/mobilenet_v3_small.tflite")
    parser.add_argument(
        "--manifest-path",
        default="data/raw/field_photos/manifest.json",
    )
    parser.add_argument(
        "--output-path",
        default="data/vision/field_benchmark.json",
    )
    parser.add_argument(
        "--reference-mode",
        choices=REFERENCE_MODES,
        default="sprite_only",
        help=(
            "sprite_only=in-game embeddings only (legacy). "
            "physical_loo=leave-one-out field prototypes. "
            "hybrid_loo=field LOO UNION in-game derived with field-source bonus."
        ),
    )
    parser.add_argument(
        "--ocr-kinds",
        default="",
        help=(
            "Comma-separated object kinds that may use OCR fusion. "
            "Empty keeps OCR for all kinds. "
            f"Recommended with physical_loo/hybrid_loo: "
            f"{','.join(sorted(TEXT_OCR_OBJECT_KINDS))}"
        ),
    )
    parser.add_argument(
        "--ocr-text-kinds-only",
        action="store_true",
        help=f"Shortcut for --ocr-kinds {','.join(sorted(TEXT_OCR_OBJECT_KINDS))}",
    )
    parser.add_argument(
        "--object-kinds",
        default="",
        help=(
            "Comma-separated object kinds to evaluate (subset bench). "
            "Empty evaluates all eligible kinds."
        ),
    )
    parser.add_argument(
        "--limit",
        type=int,
        default=0,
        help="Optional max probe count after object-kind filter (0 = no limit).",
    )
    args = parser.parse_args()
    ocr_kinds: frozenset[str] | None
    if args.ocr_text_kinds_only:
        ocr_kinds = TEXT_OCR_OBJECT_KINDS
    elif str(args.ocr_kinds).strip():
        ocr_kinds = frozenset(
            part.strip() for part in str(args.ocr_kinds).split(",") if part.strip()
        )
    else:
        ocr_kinds = None
    kind_filter: frozenset[str] | None = None
    if str(args.object_kinds).strip():
        kind_filter = frozenset(
            part.strip() for part in str(args.object_kinds).split(",") if part.strip()
        )

    result = benchmark_field_photos(
        db_path=PROJECT_ROOT / args.db_path,
        model_path=PROJECT_ROOT / args.model_path,
        manifest_path=PROJECT_ROOT / args.manifest_path,
        output_path=PROJECT_ROOT / args.output_path,
        reference_mode=args.reference_mode,
        ocr_object_kinds=ocr_kinds,
        object_kinds=kind_filter,
        limit=args.limit if args.limit > 0 else None,
    )
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
