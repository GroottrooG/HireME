#!/usr/bin/env bash
# The private beta's numbers (KAN-22). Run on the VM, in the folder with docker-compose.prod.yml. Only reads.
#
#   ./beta-stats.sh
set -euo pipefail

HIREME_DIR="${HIREME_DIR:-$HOME/hireme}"

docker compose -f "$HIREME_DIR/docker-compose.prod.yml" exec -T mongodb mongosh --quiet hireme --eval '
    const hasFilter = { $or: ["keywords", "locations", "companies"].map(f => ({ [f + ".0"]: { $exists: true } })) };
    const clicks = db.apply_links.aggregate([{ $group: { _id: null, n: { $sum: "$clicks" } } }]).toArray();
    print("Users started:       " + db.users.countDocuments());
    print("Users with filters:  " + db.subscriptions.countDocuments(hasFilter));
    print("Users with alerts on:" + " " + db.subscriptions.countDocuments({ active: true }));
    print("Alerts sent:         " + db.alerts.countDocuments());
    print("Users with an alert: " + db.alerts.distinct("chatId").length);
    print("Alerts clicked:      " + db.apply_links.countDocuments({ clicks: { $gt: 0 } }));
    print("Apply clicks:        " + (clicks.length ? clicks[0].n : 0));'
