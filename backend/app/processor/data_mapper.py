# Nhận vào danh sách permission string từ client.
# Tra cứu permission_data_map.json → gắn data_type + sensitivity score.
# Trả về DataMapperOutput (Pydantic model, định nghĩa trong schemas/response.py).

import json
import logging
from pathlib import Path
from typing import Optional

from app.schemas.response import (
    AggregatedDataType,
    DataMapperOutput,
    DataTypeDetail,
    MappedPermission,
)

logger = logging.getLogger(__name__)

DATA_DIR = Path(__file__).resolve().parents[2] / "data"


# Load & cache JSON data
def load_json(path: Path) -> dict:
    if not path.exists():
        raise FileNotFoundError(f"Data file not found: {path}")
    with path.open(encoding="utf-8") as f:
        return json.load(f)

# Module-level cache — load một lần duy nhất khi import
PERMISSION_MAP: Optional[dict] = None
SENSITIVITY_MAP: Optional[dict] = None  # key → (level, score)

def get_permission_map() -> dict:
    global PERMISSION_MAP
    if PERMISSION_MAP is None:
        PERMISSION_MAP = load_json(DATA_DIR / "permission_data_map.json")
    return PERMISSION_MAP

def get_sensitivity_map() -> dict:

    # Build reverse index từ sensitivity_weights.json: data_type_key → (level_name, score)
    global SENSITIVITY_MAP
    if SENSITIVITY_MAP is None:
        raw = load_json(DATA_DIR / "sensitivity_weights.json")
        mapping = {}
        for level_name, meta in raw["sensitivity_levels"].items():
            score: int = meta["score"]
            for dt_key in meta["data_types"]:
                mapping[dt_key] = (level_name, score)
        SENSITIVITY_MAP = mapping
    return SENSITIVITY_MAP


def preload_data_maps() -> None:
    """Pre-load JSON data maps lúc startup. Fail-fast nếu file thiếu/hỏng."""
    logger.info("Pre-loading permission_data_map.json...")
    get_permission_map()
    logger.info("Pre-loading sensitivity_weights.json...")
    get_sensitivity_map()
    logger.info("Data maps loaded successfully.")


# Internal helpers
def resolve_sensitivity(data_type_key: str) -> tuple:
    # Trả về (level, score) cho một data_type key. Mặc định low/1 nếu không tìm thấy.
    return get_sensitivity_map().get(data_type_key, ("low", 1))


def short_name(permission: str) -> str:
    # 'android.permission.CAMERA' → 'CAMERA'
    return permission.rsplit(".", 1)[-1]


# Public API
def map_permissions(permissions: list, total_permissions_count: Optional[int] = None) -> DataMapperOutput:
    # Map danh sách Android permission sang data types kèm sensitivity score.
    # Permission không có trong permission_data_map.json sẽ bị bỏ qua và log ở DEBUG.
    # aggregated_data_types được sắp xếp theo score giảm dần, sau đó label tăng dần.

    perm_map = get_permission_map()

    mapped: list = []
    # aggregated index: data_type_key → dict (tránh duplicate)
    aggregated: dict = {}
    skipped: list = []

    for perm in permissions:
        perm = perm.strip()
        entry = perm_map.get(perm)

        if entry is None:
            skipped.append(perm)
            continue

        # Build data_types list cho permission này
        data_types: list = []
        dominant_score = 0
        dominant_level = "low"

        for dt in entry["data_types"]:
            key: str = dt["key"]
            label: str = dt["label"]
            level, score =resolve_sensitivity(key)

            data_types.append(DataTypeDetail(
                key=key,
                label=label,
                sensitivity=level,
                score=score,
            ))

            # Cập nhật dominant (score cao nhất)
            if score > dominant_score:
                dominant_score = score
                dominant_level = level

            # Cập nhật aggregated index
            if key not in aggregated:
                aggregated[key] = {
                    "key": key,
                    "label": label,
                    "sensitivity": level,
                    "score": score,
                    "permissions": [],
                }
            aggregated[key]["permissions"].append(perm)

        mapped.append(MappedPermission(
            permission=perm,
            short_name=short_name(perm),
            description=entry.get("description", ""),
            data_types=data_types,
            dominant_sensitivity=dominant_level,
            dominant_score=dominant_score,
        ))

    # Log các permission không tìm thấy
    if skipped:
        logger.debug(
            "map_permissions: %d permission(s) not found in map: %s",
            len(skipped),
            skipped,
        )

    # Build aggregated list, sort: score DESC, label ASC
    aggregated_list: list = sorted(
        [
            AggregatedDataType(
                key=v["key"],
                label=v["label"],
                sensitivity=v["sensitivity"],
                score=v["score"],
                permissions=v["permissions"],
            )
            for v in aggregated.values()
        ],
        key=lambda x: (-x.score, x.label),
    )

    return DataMapperOutput(
        mapped=mapped,
        aggregated_data_types=aggregated_list,
        total_permissions_received=total_permissions_count if total_permissions_count is not None else len(permissions),
        total_permissions_mapped=len(mapped),
    )



# Test main
def main():
    """Simple test function to validate data_mapper module."""
    import json as json_module

    # Sample permissions to test
    test_permissions = [
        "android.permission.READ_CONTACTS",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.CAMERA",
        "android.permission.READ_SMS",
        "android.permission.USE_SIP"
    ]

    print("=" * 80)
    print("DATA MAPPER TEST")
    print("=" * 80)
    print(f"\nInput permissions ({len(test_permissions)}):")
    for perm in test_permissions:
        print(f"  - {perm}")

    # Map permissions
    result = map_permissions(test_permissions)

    # Pretty print result
    print("\n" + "=" * 80)
    print("OUTPUT (JSON):")
    print("=" * 80)
    print(json_module.dumps(result.model_dump(), indent=2, ensure_ascii=False))

    print("\n" + "=" * 80)
    print("SUMMARY:")
    print("=" * 80)
    print(f"Total permissions received: {result.total_permissions_received}")
    print(f"Total permissions mapped: {result.total_permissions_mapped}")
    print(f"Total aggregated data types: {len(result.aggregated_data_types)}")
    print(f"Highest sensitivity level: {result.aggregated_data_types[0].sensitivity if result.aggregated_data_types else 'N/A'}")
    print("=" * 80 + "\n")


if __name__ == "__main__":
    main()
