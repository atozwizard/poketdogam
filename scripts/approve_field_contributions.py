#!/usr/bin/env python3
"""기여 매니페스트의 pending 항목을 사람 확인 후 승인한다.

Openverse용 review_field_photo_manifest.py 의 HTTPS 라이선스 URL 검사는
owner_granted / personal_use 가족 사진에 맞지 않는다.
이 스크립트는 시각·프라이버시·권리자 선언을 사람이 확인했다는 기록만 남긴다.

승인 후 promote_field_contributions.py 로 본 필드 매니페스트에 올릴 수 있다.
personal_use_only=true 항목은 공개 CC 표기·외부 배포 후보가 아니다.
"""

from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path
import argparse
import json


PROJECT_ROOT = Path(__file__).resolve().parents[1]
DEFAULT_MANIFEST = "data/raw/field_photos/contributions_manifest.json"


def _recompute_counts(items: list[dict[str, object]]) -> dict[str, int]:
    """매니페스트 항목 집계를 다시 계산한다."""
    return {
        "items": len(items),
        "species": len({int(i["expected_pokemon_id"]) for i in items}),
        "creators": len({str(i["source_creator"]).casefold() for i in items}),
        "pending": sum(1 for i in items if str(i.get("review_status")) == "pending"),
        "approved": sum(
            1
            for i in items
            if str(i.get("review_status")) in {"approved", "benchmark_ready"}
        ),
        "rejected": sum(1 for i in items if str(i.get("review_status")) == "rejected"),
    }


def _write_manifest(manifest_path: Path, payload: dict[str, object]) -> None:
    temporary = manifest_path.with_suffix(".tmp")
    temporary.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temporary.replace(manifest_path)


def _load_items(manifest_path: Path) -> tuple[dict[str, object], list[dict[str, object]]]:
    if not manifest_path.exists():
        raise FileNotFoundError(f"manifest not found: {manifest_path}")
    payload = json.loads(manifest_path.read_text(encoding="utf-8"))
    items = list(payload.get("items") or [])
    return payload, items


def list_pending(*, manifest_path: Path) -> dict[str, object]:
    """pending 항목만 골라 요약한다."""
    if not manifest_path.exists():
        return {"pending_count": 0, "pending": [], "manifest_counts": {}}
    payload, items = _load_items(manifest_path)
    pending = [
        {
            "source_id": str(item.get("source_id") or ""),
            "pokemon_id": int(item.get("expected_pokemon_id") or 0),
            "creator": str(item.get("source_creator") or ""),
            "object_kind": str(item.get("object_kind") or ""),
            "local_path": str(item.get("local_path") or ""),
        }
        for item in items
        if str(item.get("review_status") or "") == "pending"
    ]
    counts = payload.get("counts") or _recompute_counts(items)
    return {
        "pending_count": len(pending),
        "pending": pending,
        "manifest_counts": counts,
    }


def _select_items(
    items: list[dict[str, object]],
    *,
    source_ids: set[str] | None,
    pokemon_ids: set[int] | None,
    all_pending: bool,
    allow_statuses: set[str],
) -> tuple[list[dict[str, object]], list[dict[str, object]]]:
    """선택 조건에 맞는 항목과 건너뛴 항목을 나눈다."""
    selected: list[dict[str, object]] = []
    skipped: list[dict[str, object]] = []
    for item in items:
        source_id = str(item.get("source_id") or "")
        pokemon_id = int(item.get("expected_pokemon_id") or 0)
        status = str(item.get("review_status") or "")
        matched = False
        if all_pending and status == "pending":
            matched = True
        if source_ids and source_id in source_ids:
            matched = True
        if pokemon_ids and pokemon_id in pokemon_ids and status == "pending":
            matched = True
        if not matched:
            continue
        if status not in allow_statuses:
            skipped.append({"source_id": source_id, "reason": f"status={status}"})
            continue
        selected.append(item)
    return selected, skipped


def approve_contributions(
    *,
    manifest_path: Path,
    source_ids: set[str] | None,
    pokemon_ids: set[int] | None,
    all_pending: bool,
    reviewer: str,
    note: str,
) -> dict[str, object]:
    payload, items = _load_items(manifest_path)
    if not items:
        raise ValueError("contributions manifest has no items")

    reviewed_at = datetime.now(timezone.utc).replace(microsecond=0).isoformat()
    selected, skipped = _select_items(
        items,
        source_ids=source_ids,
        pokemon_ids=pokemon_ids,
        all_pending=all_pending,
        allow_statuses={"pending", "approved", "benchmark_ready"},
    )
    approved: list[str] = []

    for item in selected:
        personal = bool(item.get("personal_use_only")) or item.get("license_code") == "owner_granted"
        item["review_status"] = "approved"
        item["benchmark_eligible"] = True
        item["visual_review_status"] = "approved"
        item["visual_review_reason"] = (
            note
            or "human visual/privacy check; single labeled subject; no identifiable person"
        )
        item["license_verification_status"] = (
            "owner_declaration_accepted"
            if personal
            else "contributor_declared_license_accepted"
        )
        item["license_review"] = {
            "verified": True,
            "method": "human_owner_or_contributor_declaration",
            "reviewer": reviewer,
            "reviewed_at": reviewed_at,
            "personal_use_only": personal,
            "public_release_allowed": bool(item.get("public_release_allowed")) and not personal,
            "reason": "local PoC contribution path; not Openverse HTTPS license scrape",
        }
        item["personal_use_only"] = personal
        if personal:
            item["public_release_allowed"] = False
        approved.append(str(item.get("source_id") or ""))

    payload["items"] = items
    payload["updated_at"] = reviewed_at
    payload["counts"] = _recompute_counts(items)
    _write_manifest(manifest_path, payload)
    return {
        "approved_count": len(approved),
        "approved_source_ids": approved,
        "skipped": skipped,
        "manifest_counts": payload["counts"],
    }


def reject_contributions(
    *,
    manifest_path: Path,
    source_ids: set[str] | None,
    pokemon_ids: set[int] | None,
    all_pending: bool,
    reviewer: str,
    reason: str,
) -> dict[str, object]:
    """pending 항목을 거절한다. 승격 대상에서 제외한다."""
    payload, items = _load_items(manifest_path)
    if not items:
        raise ValueError("contributions manifest has no items")

    reviewed_at = datetime.now(timezone.utc).replace(microsecond=0).isoformat()
    selected, skipped = _select_items(
        items,
        source_ids=source_ids,
        pokemon_ids=pokemon_ids,
        all_pending=all_pending,
        allow_statuses={"pending"},
    )
    rejected: list[str] = []
    note = reason.strip() or "human visual/privacy reject"

    for item in selected:
        item["review_status"] = "rejected"
        item["benchmark_eligible"] = False
        item["visual_review_status"] = "rejected"
        item["visual_review_reason"] = note
        item["license_review"] = {
            "verified": False,
            "method": "human_reject",
            "reviewer": reviewer,
            "reviewed_at": reviewed_at,
            "reason": note,
        }
        rejected.append(str(item.get("source_id") or ""))

    payload["items"] = items
    payload["updated_at"] = reviewed_at
    payload["counts"] = _recompute_counts(items)
    _write_manifest(manifest_path, payload)
    return {
        "rejected_count": len(rejected),
        "rejected_source_ids": rejected,
        "skipped": skipped,
        "manifest_counts": payload["counts"],
    }


def main() -> None:
    parser = argparse.ArgumentParser(
        description="기여 pending 항목을 사람 확인 후 승인하거나 거절한다."
    )
    parser.add_argument("--manifest", default=DEFAULT_MANIFEST)
    parser.add_argument("--reviewer", default="", help="확인한 사람 이름 (목록 조회 제외 필수)")
    parser.add_argument("--note", default="")
    parser.add_argument(
        "--reason",
        default="",
        help="거절 사유 (--reject 시). 비우면 기본 문구를 쓴다",
    )
    parser.add_argument("--source-id", action="append", default=[])
    parser.add_argument("--pokemon-id", type=int, action="append", default=[])
    parser.add_argument(
        "--all-pending",
        action="store_true",
        help="pending 전부 대상(시각 확인을 이미 마쳤을 때만)",
    )
    parser.add_argument(
        "--list-pending",
        action="store_true",
        help="pending 목록만 출력하고 종료한다",
    )
    parser.add_argument(
        "--reject",
        action="store_true",
        help="선택한 pending 을 rejected 로 표시한다",
    )
    args = parser.parse_args()

    if args.list_pending:
        result = list_pending(manifest_path=PROJECT_ROOT / args.manifest)
        print(json.dumps(result, ensure_ascii=False, indent=2))
        return

    if not args.reviewer.strip():
        raise SystemExit("--reviewer 가 필요합니다 (--list-pending 제외)")
    if not args.all_pending and not args.source_id and not args.pokemon_id:
        raise SystemExit(
            "하나를 지정하세요: --source-id / --pokemon-id / --all-pending"
        )

    if args.reject:
        result = reject_contributions(
            manifest_path=PROJECT_ROOT / args.manifest,
            source_ids=set(args.source_id) or None,
            pokemon_ids=set(args.pokemon_id) or None,
            all_pending=args.all_pending,
            reviewer=args.reviewer,
            reason=args.reason or args.note,
        )
    else:
        result = approve_contributions(
            manifest_path=PROJECT_ROOT / args.manifest,
            source_ids=set(args.source_id) or None,
            pokemon_ids=set(args.pokemon_id) or None,
            all_pending=args.all_pending,
            reviewer=args.reviewer,
            note=args.note,
        )
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
