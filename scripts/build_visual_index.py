from __future__ import annotations

from array import array
from concurrent.futures import ThreadPoolExecutor, as_completed
from contextlib import closing
from datetime import datetime, timezone
import argparse
import base64
import hashlib
import json
import math
from pathlib import Path
import sqlite3
import sys
import tempfile
from uuid import NAMESPACE_URL, uuid5

import httpx


PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from app.vision.visual_matcher import MODEL_ID
from scripts.build_local_dex.normalize_dex import form_uuid
from scripts.build_local_dex.normalize_pokeapi import _form_name, _url_resource_id
from scripts.recognition_db import default_recognition_db


MODEL_SHA256 = "bbbb4c51a55a53905af1daec995ca1aae355046f8839bb8c9f5ce9271394bc40"


def build_visual_index(
    *,
    db_path: Path,
    cache_dir: Path,
    model_path: Path,
    output_path: Path,
    generation: int | None = 1,
    max_workers: int = 10,
    augmentations: int = 4,
) -> dict[str, object]:
    _verify_model(model_path)
    generations = list(range(1, 11)) if generation is None else [generation]
    references: list[dict[str, object]] = []
    for gen in generations:
        references.extend(_reference_records(cache_dir, db_path, generation=gen))
    if not references:
        raise ValueError(f"no visual reference metadata found for generation {generation}")

    with tempfile.TemporaryDirectory(prefix="poketdogam-visual-") as temp_dir:
        temp = Path(temp_dir)
        downloaded = _download_references(references, temp, max_workers=max_workers)
        embedding_rows = _embed_references(
            downloaded,
            model_path,
            generation=generation if generation is not None else 0,
            augmentations=augmentations,
        )

    _persist_embeddings(db_path, embedding_rows, generation_scope=generation)
    _export_android_index(
        db_path,
        output_path,
        generation=generation if generation is not None else 0,
        source_records=references,
    )

    species_count = len({int(row["pokemon_id"]) for row in embedding_rows})
    form_count = len({str(row["form_id"]) for row in embedding_rows})
    return {
        "model_id": MODEL_ID,
        "model_sha256": MODEL_SHA256,
        "generation": generation,
        "species_count": species_count,
        "form_count": form_count,
        "reference_count": len(embedding_rows),
        "augmentations_per_sprite": augmentations,
        "output_path": str(output_path),
        "policy": "derived numeric embeddings only; source images are temporary and excluded",
    }


def _reference_records(
    cache_dir: Path,
    db_path: Path,
    *,
    generation: int,
) -> list[dict[str, object]]:
    generation_name = f"generation-{_roman(generation)}"
    with closing(sqlite3.connect(db_path)) as conn:
        valid_forms = {
            str(row[0])
            for row in conn.execute(
                """
                select f.form_id
                from pokemon_forms f
                join pokemon_species s on s.pokemon_id = f.pokemon_id
                where s.generation = ?
                """,
                (generation,),
            )
        }

    records: list[dict[str, object]] = []
    for species_path in sorted((cache_dir / "pokemon-species").glob("*.json")):
        species = json.loads(species_path.read_text(encoding="utf-8"))
        if (species.get("generation") or {}).get("name") != generation_name:
            continue
        pokemon_id = int(species["id"])
        seen_form_names: set[str] = set()
        for variety in species.get("varieties", []):
            if not isinstance(variety, dict):
                continue
            pokemon_ref = variety.get("pokemon")
            if not isinstance(pokemon_ref, dict):
                continue
            resource_id = _url_resource_id(str(pokemon_ref.get("url") or ""))
            resource_path = (
                cache_dir / "pokemon" / f"{resource_id}.json"
                if variety.get("is_default")
                else cache_dir / "pokemon-varieties" / f"{resource_id}.json"
            )
            if not resource_path.exists():
                continue
            pokemon = json.loads(resource_path.read_text(encoding="utf-8"))
            variety_name = str(pokemon.get("name") or pokemon_ref.get("name") or "")
            if variety.get("is_default"):
                form_name = "base"
            else:
                form_name = _form_name(str(species.get("name") or ""), variety_name)
                if not form_name or form_name in seen_form_names:
                    form_name = f"{form_name or 'variant'}-{resource_id}"
            seen_form_names.add(form_name)
            candidate_form_id = form_uuid(pokemon_id, form_name)
            if candidate_form_id not in valid_forms:
                continue
            # Gen1–6: artwork → home → default sprite (여러 매체가 도움이 됨).
            # Gen7–9: official-artwork + HOME만 사용(최대 2). shiny·기본 스프라이트는
            # 실패 종 분석에서 노이즈가 커서 제외. HOME은 2D 아트와 다른 시점/재질로
            # Gen8–9 partial 시나리오 격차를 줄이는 근거가 있음(오염 없는 파생 소스).
            source_urls = _sprite_source_urls(pokemon, include_shiny=False)
            if generation >= 7:
                source_urls = source_urls[:2]
            for source_url in source_urls:
                records.append(
                    {
                        "form_id": candidate_form_id,
                        "pokemon_id": pokemon_id,
                        "form_name": form_name,
                        "source_url": source_url,
                        "generation": generation,
                    }
                )
    return records


def _download_references(
    records: list[dict[str, object]],
    output_dir: Path,
    *,
    max_workers: int,
) -> list[dict[str, object]]:
    def download(record: dict[str, object]) -> dict[str, object]:
        url = str(record["source_url"])
        response = httpx.get(url, timeout=45.0, follow_redirects=True)
        response.raise_for_status()
        output_dir.mkdir(parents=True, exist_ok=True)
        digest = _sha256_text(url)[:16]
        path = output_dir / f"{record['form_id']}-{digest}.png"
        path.write_bytes(response.content)
        return {**record, "path": path}

    downloaded: list[dict[str, object]] = []
    with ThreadPoolExecutor(max_workers=max_workers) as executor:
        futures = [executor.submit(download, record) for record in records]
        for future in as_completed(futures):
            downloaded.append(future.result())
    return sorted(downloaded, key=lambda item: (int(item["pokemon_id"]), str(item["form_name"])))


def _embed_references(
    records: list[dict[str, object]],
    model_path: Path,
    *,
    generation: int,
    augmentations: int = 4,
) -> list[dict[str, object]]:
    try:
        import mediapipe as mp
        from PIL import Image, ImageEnhance, ImageFilter
    except ImportError as exc:
        raise RuntimeError("Run with `uv run --extra vision` to build visual embeddings") from exc

    options = mp.tasks.vision.ImageEmbedderOptions(
        base_options=mp.tasks.BaseOptions(model_asset_path=str(model_path)),
        running_mode=mp.tasks.vision.RunningMode.IMAGE,
        l2_normalize=True,
        quantize=False,
    )
    built_at = datetime.now(timezone.utc).replace(microsecond=0).isoformat()
    rows: list[dict[str, object]] = []
    with mp.tasks.vision.ImageEmbedder.create_from_options(options) as embedder:
        for record in records:
            try:
                with Image.open(record["path"]) as source:
                    variants = _sprite_variants(source.convert("RGBA"), count=max(1, augmentations))
            except OSError:
                continue
            for variant_index, variant in enumerate(variants):
                result = embedder.embed(
                    mp.Image(
                        image_format=mp.ImageFormat.SRGB,
                        data=__import__("numpy").asarray(variant.convert("RGB")),
                    )
                )
                if not result.embeddings:
                    continue
                values = [float(value) for value in result.embeddings[0].embedding]
                norm = math.sqrt(sum(value * value for value in values))
                if norm <= 0:
                    continue
                normalized = array("f", (value / norm for value in values))
                source_url = str(record["source_url"])
                reference_id = str(
                    uuid5(
                        NAMESPACE_URL,
                        (
                            f"poketdogam:visual:{MODEL_ID}:{record['form_id']}:"
                            f"{_sha256_text(source_url)}:aug{variant_index}"
                        ),
                    )
                )
                rows.append(
                    {
                        "reference_id": reference_id,
                        "form_id": str(record["form_id"]),
                        "pokemon_id": int(record["pokemon_id"]),
                        "model_id": MODEL_ID,
                        "embedding_blob": normalized.tobytes(),
                        "dimension": len(normalized),
                        "reference_kind": "temporary_source_to_derived_embedding",
                        "source_name": "pokeapi-sprite-metadata",
                        "source_url_sha256": _sha256_text(f"{source_url}:aug{variant_index}"),
                        "generation_scope": int(record.get("generation") or generation),
                        "created_at": built_at,
                    }
                )
    return rows


def _sprite_variants(image, *, count: int) -> list[object]:
    """카메라형 파생 변형을 만든다.

    holdout(`_make_holdout_image`)과 동일한 시드·노이즈·JPEG·가림막 레시피는
    쓰지 않는다. 배경·각도·밝기·대비·약한 블러·비중심 배치·부분 크롭만 사용한다.
    """
    from PIL import Image, ImageEnhance, ImageFilter, ImageOps

    base = image.convert("RGBA")
    variants = [base.convert("RGB")]
    backgrounds = [
        (245, 245, 240),
        (36, 40, 48),
        (176, 150, 120),
        (72, 118, 84),
        (210, 180, 160),
        (120, 160, 200),
        (60, 60, 70),
        (230, 210, 190),
        (20, 24, 40),
        (250, 250, 250),
        (90, 70, 50),
        (140, 180, 140),
        (48, 64, 96),
        (200, 190, 170),
        (30, 50, 40),
        (180, 120, 100),
    ]
    # scale, angle, offset_x_frac, offset_y_frac, brightness, contrast, blur, mirror, crop_box
    placements: list[tuple[object, ...]] = [
        (0.42, -8, 0.50, 0.50, 1.00, 1.00, 0.00, False, None),
        (0.55, 6, 0.35, 0.40, 0.85, 1.05, 0.00, False, None),
        (0.68, -4, 0.62, 0.55, 1.00, 1.15, 0.50, False, None),
        (0.48, 10, 0.45, 0.62, 0.78, 1.10, 0.00, True, None),
        (0.75, -11, 0.40, 0.35, 1.05, 0.95, 0.35, False, (0.15, 0.10, 0.95, 0.90)),
        (0.60, 3, 0.55, 0.48, 0.90, 1.20, 0.00, False, (0.05, 0.20, 0.85, 0.95)),
        (0.38, -6, 0.50, 0.50, 0.72, 1.00, 0.00, False, None),
        (0.82, 7, 0.30, 0.50, 1.00, 1.00, 0.60, False, (0.20, 0.05, 1.00, 0.80)),
        (0.50, -9, 0.65, 0.30, 1.10, 1.10, 0.00, True, None),
        (0.70, 2, 0.50, 0.70, 0.88, 1.18, 0.40, False, None),
        (0.45, 12, 0.25, 0.55, 0.95, 1.00, 0.00, False, (0.10, 0.15, 0.90, 0.85)),
        (0.58, -3, 0.50, 0.50, 1.00, 1.25, 0.70, False, None),
        (0.66, 5, 0.42, 0.42, 0.80, 1.08, 0.00, True, None),
        (0.52, -7, 0.58, 0.60, 1.00, 1.00, 0.25, False, (0.00, 0.25, 0.75, 1.00)),
        (0.40, 9, 0.50, 0.45, 0.70, 1.15, 0.00, False, None),
        (0.78, -5, 0.48, 0.52, 1.08, 0.92, 0.45, False, None),
    ]
    for index, background in enumerate(backgrounds):
        if len(variants) >= count:
            break
        scale, angle, ox, oy, bright, contrast, blur, mirror, crop = placements[
            index % len(placements)
        ]
        subject = base
        if crop is not None:
            left_f, top_f, right_f, bottom_f = crop  # type: ignore[misc]
            box = (
                int(subject.width * float(left_f)),
                int(subject.height * float(top_f)),
                int(subject.width * float(right_f)),
                int(subject.height * float(bottom_f)),
            )
            if box[2] > box[0] + 4 and box[3] > box[1] + 4:
                subject = subject.crop(box)
        if mirror:
            subject = ImageOps.mirror(subject)
        canvas = Image.new(
            "RGB",
            (max(subject.width * 2, 360), max(subject.height * 2, 360)),
            background,
        )
        width = max(1, int(subject.width * float(scale)))
        height = max(1, int(subject.height * float(scale)))
        resized = subject.resize((width, height), Image.Resampling.LANCZOS)
        rotated = resized.rotate(
            float(angle), expand=True, resample=Image.Resampling.BICUBIC
        )
        max_left = max(0, canvas.width - rotated.width)
        max_top = max(0, canvas.height - rotated.height)
        left = int(max_left * float(ox)) if max_left else 0
        top = int(max_top * float(oy)) if max_top else 0
        paste = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        paste.paste(rotated, (left, top), rotated)
        composed = canvas.convert("RGBA")
        composed.alpha_composite(paste)
        tinted = composed.convert("RGB")
        if float(bright) != 1.0:
            tinted = ImageEnhance.Brightness(tinted).enhance(float(bright))
        if float(contrast) != 1.0:
            tinted = ImageEnhance.Contrast(tinted).enhance(float(contrast))
        if float(blur) > 0:
            tinted = tinted.filter(ImageFilter.GaussianBlur(float(blur)))
        variants.append(tinted)
    return variants[:count]


def _persist_embeddings(
    db_path: Path,
    rows: list[dict[str, object]],
    *,
    generation_scope: int | None,
) -> None:
    with closing(sqlite3.connect(db_path)) as conn:
        conn.execute("pragma foreign_keys = on")
        conn.execute(
            """
            create table if not exists visual_reference_embeddings (
                reference_id text primary key,
                form_id text not null references pokemon_forms(form_id),
                model_id text not null,
                embedding_blob blob not null,
                dimension integer not null,
                reference_kind text not null,
                source_name text not null,
                source_url_sha256 text not null,
                generation_scope integer not null,
                created_at text not null
            )
            """
        )
        if generation_scope is None or generation_scope == 0:
            conn.execute(
                """
                delete from visual_reference_embeddings
                where model_id = ?
                  and reference_kind = 'temporary_source_to_derived_embedding'
                """,
                (MODEL_ID,),
            )
        else:
            # Only replace temporary in-game derived refs for this generation.
            # Preserve open-license field photo embeddings.
            conn.execute(
                """
                delete from visual_reference_embeddings
                where model_id = ?
                  and generation_scope = ?
                  and reference_kind = 'temporary_source_to_derived_embedding'
                """,
                (MODEL_ID, int(generation_scope)),
            )
        columns = [
            "reference_id",
            "form_id",
            "model_id",
            "embedding_blob",
            "dimension",
            "reference_kind",
            "source_name",
            "source_url_sha256",
            "generation_scope",
            "created_at",
        ]
        conn.executemany(
            f"insert into visual_reference_embeddings ({','.join(columns)}) "
            f"values ({','.join('?' for _ in columns)})",
            [[row[column] for column in columns] for row in rows],
        )
        conn.commit()


def _original_source_ranks(records: list[dict[str, object]]) -> dict[str, int]:
    """변형하지 않은 원본 그림의 해시마다 고르는 순서(작을수록 먼저)를 돌려준다.

    실물 사진 63장으로 비교했을 때 HOME 그림이 공식 그림이나 게임 스프라이트보다
    정답이 많았다(2026-12-24 실험). 그래서 HOME, 공식 그림, 스프라이트 순으로 고른다.
    `aug0`은 `_sprite_variants`가 만드는 첫 그림, 곧 변형 전 원본을 뜻한다.
    """
    ranks: dict[str, int] = {}
    for record in records:
        url = str(record["source_url"])
        if "/other/home/" in url:
            rank = 0
        elif "/other/official-artwork/" in url:
            rank = 1
        else:
            rank = 2
        ranks[_sha256_text(f"{url}:aug0")] = rank
    return ranks


def _export_android_index(
    db_path: Path,
    output_path: Path,
    *,
    generation: int,
    source_records: list[dict[str, object]],
) -> None:
    """폼마다 원본 그림의 특징 하나를 골라 앱용 JSON으로 저장한다. DB는 읽기만 한다.

    reference_id는 해시라서 그 순서로 고르면 포켓몬이 아주 작은 변형 그림이 섞인다.
    원본 그림의 해시와 맞는 행만 쓰므로 실물 시험 사진의 특징도 들어가지 않는다.
    원본 그림이 하나도 없는 폼이 있으면 ValueError를 낸다.
    """
    ranks = _original_source_ranks(source_records)
    query = """
        select v.form_id, f.pokemon_id, v.dimension, v.embedding_blob, v.source_url_sha256
        from visual_reference_embeddings v
        join pokemon_forms f on f.form_id = v.form_id
        where v.model_id = ?
          and v.reference_kind = 'temporary_source_to_derived_embedding'
    """
    parameters: list[object] = [MODEL_ID]
    scope = "all_generations_all_forms"
    if generation != 0:
        query += " and v.generation_scope = ?"
        parameters.append(generation)
        scope = f"generation_{generation}_all_forms"
    query += " order by f.pokemon_id, f.form_name, v.reference_id"
    with closing(sqlite3.connect(f"{db_path.resolve().as_uri()}?mode=ro", uri=True)) as conn:
        conn.row_factory = sqlite3.Row
        rows = conn.execute(query, parameters).fetchall()

    best: dict[str, tuple[int, sqlite3.Row] | None] = {}
    for row in rows:
        form_id = str(row["form_id"])
        current = best.setdefault(form_id, None)
        rank = ranks.get(str(row["source_url_sha256"]))
        if rank is not None and (current is None or rank < current[0]):
            best[form_id] = (rank, row)
    missing = [form_id for form_id, chosen in best.items() if chosen is None]
    if missing:
        raise ValueError(f"original reference missing for {len(missing)} forms: {missing[:3]}")
    collapsed = [chosen[1] for chosen in best.values() if chosen is not None]
    payload = {
        "schema_version": 1,
        "model_id": MODEL_ID,
        "model_sha256": MODEL_SHA256,
        "scope": scope,
        "reference_count": len(collapsed),
        "items": [
            {
                "form_id": str(row["form_id"]),
                "pokemon_id": int(row["pokemon_id"]),
                "dimension": int(row["dimension"]),
                "embedding_base64": base64.b64encode(row["embedding_blob"]).decode("ascii"),
            }
            for row in collapsed
        ],
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")


def export_existing_index(
    *,
    db_path: Path,
    cache_dir: Path,
    output_path: Path,
    generation: int,
) -> None:
    """그림을 내려받거나 DB를 고치지 않고, DB에 있는 특징으로 앱용 JSON만 다시 만든다."""
    _export_android_index(
        db_path,
        output_path,
        generation=generation,
        source_records=_reference_records(cache_dir, db_path, generation=generation),
    )


def _preferred_sprite_url(pokemon: dict[str, object]) -> str:
    urls = _sprite_source_urls(pokemon)
    return urls[0] if urls else ""


def _sprite_source_urls(
    pokemon: dict[str, object],
    *,
    include_shiny: bool = False,
) -> list[str]:
    """Return distinct temporary source URLs (artwork/home/sprite) for embeddings."""
    sprites = pokemon.get("sprites") if isinstance(pokemon.get("sprites"), dict) else {}
    other = sprites.get("other") if isinstance(sprites.get("other"), dict) else {}
    artwork = (
        other.get("official-artwork")
        if isinstance(other.get("official-artwork"), dict)
        else {}
    )
    home = other.get("home") if isinstance(other.get("home"), dict) else {}
    candidates = [
        str(artwork.get("front_default") or ""),
        str(home.get("front_default") or ""),
        str(sprites.get("front_default") or ""),
    ]
    if include_shiny:
        candidates[1:1] = [str(artwork.get("front_shiny") or "")]
    urls: list[str] = []
    seen: set[str] = set()
    for url in candidates:
        if url.startswith("https://") and url not in seen:
            seen.add(url)
            urls.append(url)
    return urls


def _verify_model(model_path: Path) -> None:
    if not model_path.exists():
        raise FileNotFoundError(f"visual embedding model missing: {model_path}")
    digest = hashlib.sha256(model_path.read_bytes()).hexdigest()
    if digest != MODEL_SHA256:
        raise ValueError(f"visual embedding model checksum mismatch: {digest}")


def _sha256_text(value: str) -> str:
    return hashlib.sha256(value.encode("utf-8")).hexdigest()


def _roman(value: int) -> str:
    numerals = {1: "i", 2: "ii", 3: "iii", 4: "iv", 5: "v", 6: "vi", 7: "vii", 8: "viii", 9: "ix", 10: "x"}
    if value not in numerals:
        raise ValueError(f"unsupported generation: {value}")
    return numerals[value]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--db-path", default=default_recognition_db())
    parser.add_argument("--cache-dir", default="data/raw/pokeapi")
    parser.add_argument("--model-path", default="data/vision/mobilenet_v3_small.tflite")
    parser.add_argument("--output-path", default="data/vision/gen1_visual_index.json")
    parser.add_argument("--generation", type=int, default=1)
    parser.add_argument("--all-generations", action="store_true")
    parser.add_argument("--augmentations", type=int, default=4)
    parser.add_argument("--max-workers", type=int, default=10)
    parser.add_argument(
        "--export-only",
        action="store_true",
        help="DB와 그림은 그대로 두고 1~9세대 앱용 JSON만 output-path 폴더에 다시 만든다",
    )
    args = parser.parse_args()
    if args.export_only:
        output_dir = (PROJECT_ROOT / args.output_path).parent
        for generation in range(1, 10):
            export_existing_index(
                db_path=PROJECT_ROOT / args.db_path,
                cache_dir=PROJECT_ROOT / args.cache_dir,
                output_path=output_dir / f"gen{generation}_visual_index.json",
                generation=generation,
            )
        return
    result = build_visual_index(
        db_path=PROJECT_ROOT / args.db_path,
        cache_dir=PROJECT_ROOT / args.cache_dir,
        model_path=PROJECT_ROOT / args.model_path,
        output_path=PROJECT_ROOT / args.output_path,
        generation=None if args.all_generations else args.generation,
        max_workers=args.max_workers,
        augmentations=args.augmentations,
    )
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()

