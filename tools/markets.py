"""Deterministic order books for the offline tests. These are not real prices."""
import hashlib
import json


def examples(resources, work):
    data = resources / "assets/skyblock_optimizer"

    def load(name):
        return json.loads((data / (name + ".json")).read_bytes())

    keys = set(load("inferno-data")["names"]) | set(load("plates")["items"])
    # Raw minion outputs can use their game IDs directly instead of a custom display name.
    keys.update({"CRUDE_GABAGOOL", "BLAZE_ROD", "GLOWSTONE_DUST", "MAGMA_CREAM",
                 "NETHER_STALK", "SULPHUR_ORE", "MUTANT_NETHER_STALK"})
    keys.update(row["key"] for row in load("shards") if row["key"])
    paths = []
    for number in range(5):
        products = {}
        for key in sorted(keys):
            seed = hashlib.sha256(f"{key}-{number}".encode()).digest()
            price = 100 + int.from_bytes(seed[:3], "big") % 100000
            # Include expensive fusion targets, low-cost ingredients and several
            # levels of available stock to exercise the quantity-sensitive paths.
            products[key] = {
                "buy_summary": [
                    {"pricePerUnit": price, "amount": 16 + seed[3]},
                    {"pricePerUnit": price + 10, "amount": 10000000},
                ],
                "sell_summary": [
                    {"pricePerUnit": price - 25, "amount": 12 + seed[4]},
                    {"pricePerUnit": price - 50, "amount": 10000000},
                ],
                "quick_status": {"sellMovingWeek": 20000, "buyMovingWeek": 25000},
            }
        path = work / f"market-{number}.json"
        path.write_text(json.dumps({"success": True, "lastUpdated": 1797500000000 + number,
                                    "products": products}), encoding="utf-8")
        paths.append(path)
    return paths
