# Deploying HireME

HireME runs on one cloud VM with Docker Compose (KAN-21). Kubernetes comes later (Phase 5); for one small VM,
Compose is enough. This page is the runbook: set up the VM once, then deploy, back up and restore.

Two providers are described. Only section 1 and parts of section 2 differ; from section 3 on, the steps are the
same, because the images are built for both arm64 and amd64 and the whole stack is one compose file.

| | Oracle Cloud (1a) | Google Cloud (1b) |
| --- | --- | --- |
| Cost | Always Free, for ever | Free trial: $300 credit for 90 days, then paid |
| Machine | Ampere A1, **arm64**, up to 2 OCPUs and 12 GB free | e2-standard-2, **amd64**, 2 vCPUs and 8 GB |
| Catch | Free ARM capacity is often "out of capacity" | The trial ends: plan the move before day 90 |
| SSH user | `ubuntu` | the user name in your SSH key (below: `<user>`) |

Moving from one to the other: back up on the old VM, set up the new one (sections 1 to 3), restore (section 6),
then stop the old notifier. One bot token allows one notifier.

Below, `<user>` is `ubuntu` on Oracle and your own user name on GCP.

Never write a secret, an IP address or a private key into this file: the repository is public.

## The picture

```text
 GitHub                                   the VM (Oracle Ampere A1 arm64, or GCP e2-standard-2 amd64)
 ------                                   -----------------------------------------------------------
 CI passes on main                        Docker Compose: infra/docker-compose.prod.yml
   -> Images workflow (Jib)                 kafka, kafka-init, schema-registry, mongodb
   -> ghcr.io/groottroog/hireme-*  ----->   crawler, differ, matcher, notifier
        (docker compose pull)               volumes: kafka-data, mongo-data
                                          ~/hireme/.env           secrets, never committed
                                          ~/backups/hireme/       nightly MongoDB archives

 Connections:   you --SSH--> VM           the only way in (port 22)
                crawler  --HTTPS--> job boards
                notifier --HTTPS--> api.telegram.org    long polling: the bot calls out, nothing calls in
```

Nothing listens on the internet except SSH. Kafka, MongoDB and Schema Registry have no passwords, which is safe
only because of that. MongoDB, Schema Registry and Dozzle (live logs) are published on the VM's 127.0.0.1 only,
for SSH tunnels from your laptop (see "Looking inside").

## 1. Create the VM

First, on your laptop, an SSH key for this VM (both providers):

```powershell
ssh-keygen -t ed25519 -f $HOME\.ssh\hireme_vm -C <user>
```

You give the provider the **public** half (`hireme_vm.pub`). The private key never leaves your laptop; do not let
the provider generate a key pair for you.

### 1a. Oracle Cloud (Always Free)

- Shape: the **Ampere** tab, **VM.Standard.A1.Flex** (marked Always Free-eligible). Set the size yourself: in 2026
  the free allowance is reported as 2 OCPUs and 12 GB in total (it used to be 4 and 24); check
  **Governance > Limits** in your account. HireME needs about 4.5 GB. The cost estimate must say $0.
- Do not use the "Specialty and previous generation" shapes: only VM.Standard.E2.1.Micro there is free, and its
  1 GB is too small.
- Image: **Canonical Ubuntu 24.04** (the aarch64 build), not the default Oracle Linux, which this runbook does not
  cover. Boot volume: the default 47 GB is enough. Shielded instance: leave it off (not offered for A1).
- Networking: a new VCN with a public subnet, and "Assign a public IPv4 address" on.
- SSH: paste `hireme_vm.pub`. The user is `ubuntu`.
- "Out of capacity": free ARM capacity runs out in popular regions, and free resources can only be created in
  your home region. Try again at quiet hours, try 1 OCPU and 6 GB (and resize later), or upgrade to Pay As You Go
  with a $1 budget alert (reported to make capacity easier to get; Always Free stays free).
- Oracle may reclaim Always Free VMs that look idle for 7 days. As far as known, that means CPU, network **and**
  (for A1) memory use all below 20%. HireME's CPU and network use are low, so what keeps it from looking idle is
  memory: about 4.5 GB in use is over 20% of a VM up to 22 GB. Do not give the VM much more memory than it uses.
  Check Oracle's current rule ("Idle Always Free compute instances"), because it can change.

### 1b. Google Cloud (free trial)

The Always Free e2-micro (1 GB, US regions only) is far too small for HireME. The trial's $300 credit, valid for
90 days, pays for a proper VM; nothing is billed during the trial. When it ends, the trial billing account is
closed and the VM is stopped, unless you upgrade to a paid account.

1. **Account and project:** sign up for the free trial, create a project (e.g. `hireme`), and enable the
   **Compute Engine API** (Compute Engine opens it for you the first time).
2. **Budget alert:** Billing > Budgets & alerts > Create budget, for example $50 a month with emails at 50%, 90%
   and 100%. During the trial it shows how fast the credit goes; after it, it is the warning before a bill.
3. **The VM:** Compute Engine > VM instances > Create instance:
   - Region **asia-south1 (Mumbai)**, any zone.
   - Machine: **E2, e2-standard-2** (2 vCPUs, 8 GB). Check the monthly estimate on the right: it is paid from
     the credit, and should be well under $100 a month.
   - Boot disk: **Ubuntu 24.04 LTS, x86/64**, balanced persistent disk, 30 GB.
   - Firewall: leave **Allow HTTP traffic** and **Allow HTTPS traffic** unticked. Nothing on the VM serves web
     pages.
   - Security > Manage access > Add item: paste the whole line of `hireme_vm.pub`. GCP creates the user named at
     the end of that line (the `-C <user>` above).

   Or the same from a terminal with the gcloud CLI:
   ```bash
   gcloud compute instances create hireme --zone=asia-south1-a --machine-type=e2-standard-2 \
       --image-family=ubuntu-2404-lts-amd64 --image-project=ubuntu-os-cloud --boot-disk-size=30GB \
       --metadata-from-file=ssh-keys=<a file with the line "<user>:<contents of hireme_vm.pub>">
   ```
4. **The VPC firewall:** VPC network > Firewall. The `default` network comes with rules that allow SSH (22), RDP
   (3389) and ping from anywhere, plus everything inside the network. **Delete `default-allow-rdp`**: there is no
   Windows here. Keep `default-allow-ssh`. Add no rule for any other port.
5. **The external IP** is ephemeral: it can change when the VM is stopped and started. That only changes the
   address you SSH to; HireME itself needs no fixed address. A static IP costs money while the VM is stopped.

## 2. Harden it

Log in: `ssh -i ~/.ssh/hireme_vm <user>@<vm-ip>` (`ubuntu` on Oracle, your own user name on GCP).

0. **Updates first:** `sudo apt-get update && sudo apt-get upgrade -y`. Reboot if `/var/run/reboot-required` exists.
1. **SSH keys only.** Cloud images already turn passwords off, but still allow root with a key
   (`permitrootlogin without-password`) and X11 forwarding. See what is in force with
   `sudo sshd -T | grep -Ei "^(passwordauthentication|permitrootlogin|x11forwarding|maxauthtries) "`.
   Put our settings in their own file. sshd uses the **first** value it reads, and reads `sshd_config.d/` in name
   order, so `01-` wins over the image's `50-` and `60-` files:
   ```bash
   sudo tee /etc/ssh/sshd_config.d/01-hireme-hardening.conf <<'EOF'
   PasswordAuthentication no
   KbdInteractiveAuthentication no
   PermitRootLogin no
   PubkeyAuthentication yes
   X11Forwarding no
   MaxAuthTries 3
   EOF
   sudo sshd -t && sudo systemctl reload ssh      # -t checks the file first: a broken file would stop sshd
   ```
   **Keep this session open, and check from a second terminal that a new login works before closing it,** or you
   can lock yourself out. Also check that a password login is refused:
   `ssh -o PreferredAuthentications=password -o PubkeyAuthentication=no <user>@<vm-ip>` must answer
   `Permission denied (publickey)`.
2. **Firewall, on the VM:**
   ```bash
   sudo ufw default deny incoming
   sudo ufw default allow outgoing
   sudo ufw allow OpenSSH
   sudo ufw enable
   ```
   Oracle's Ubuntu images also ship iptables rules that block almost everything but SSH; leave them.
3. **Firewall, at the provider** (a second wall, in front of the VM):
   - Oracle: the subnet's security list (VCN) must allow only TCP 22 inbound. Remove anything else.
   - GCP: the VPC firewall rules (section 1b, step 4): only `default-allow-ssh` from outside.
4. **Automatic security updates:** `sudo apt update && sudo apt install -y unattended-upgrades` and
   `sudo dpkg-reconfigure -plow unattended-upgrades` (answer yes). Ubuntu images often have it on already; this
   makes sure.
5. **Docker:** install Docker Engine and the Compose plugin from Docker's apt repository
   (docs.docker.com, "Install Docker Engine on Ubuntu"). Then:
   ```bash
   sudo usermod -aG docker $USER       # log out and in again
   sudo systemctl enable docker        # starts at boot, which brings the containers back
   ```
   Check in a new session: `docker run --rm hello-world` without sudo.
6. **Look at what listens:** `sudo ss -tlnp`. Expected: sshd on 22, the DNS resolver on 127.0.0.53/54, and on GCP
   the Ops Agent (`fluent-bit` on 20202, `otelopscol` on 20201: its own health and metrics endpoints; it sends
   the VM's logs and metrics to Cloud Logging and Monitoring). The firewalls let only 22 in, so the rest is not
   reachable from outside. The Ops Agent uses about 100 to 200 MB; remove it if memory gets tight.

Done on the GCP VM on 23 December 2026: Ubuntu 24.04.5, e2-standard-2 (7.7 GB), Docker 29.10.2, Compose v5.8.1.
Automatic security updates were already on in GCP's Ubuntu image.

> **Docker and ufw:** a port published by Docker (`ports: "8081:8081"`) goes around ufw and is open to the world,
> even when ufw says it is blocked. That is why the production compose file publishes nothing, except Schema
> Registry on `127.0.0.1`, which only the VM itself can reach.

## 3. First deploy

1. **Images:** they are built by `.github/workflows/images.yml` after CI passes on `main`. The first time, start
   it by hand (Actions > Images > Run workflow) and check the four packages under your GitHub profile > Packages.
   New packages are **private**. Either make them public (Package settings > Change visibility; the code is public
   anyway), or log the VM in with a token that can only read packages:
   `docker login ghcr.io -u <github-user>` with a classic token with scope `read:packages`.
2. **Files on the VM:**
   ```bash
   mkdir -p ~/hireme ~/backups/hireme
   # from your laptop:
   scp -i ~/.ssh/hireme_vm infra/docker-compose.prod.yml infra/.env.example infra/backup/mongo-backup.sh <user>@<vm-ip>:~/hireme/
   # on the VM:
   cd ~/hireme && cp .env.example .env && chmod 600 .env && nano .env    # fill in TELEGRAM_BOT_TOKEN
   chmod +x mongo-backup.sh
   ```
   Check that the token is really in `.env` without printing it (a typo in the file name, such as `nano .en`,
   quietly saves it somewhere else, readable by every user):
   ```bash
   v=$(grep '^TELEGRAM_BOT_TOKEN=' ~/hireme/.env | cut -d= -f2-); echo "${#v} characters"; ls -la ~/hireme
   ```
   Compose checks the whole file before any command, so with an empty token even `up kafka` fails. To start the
   other services first, put a placeholder in the shell: `TELEGRAM_BOT_TOKEN=not-used-yet docker compose ...`.
   The shell's value wins over `.env`; leave the notifier out of that command.
3. **Stop the notifier on your laptop** (IntelliJ). One bot token allows one notifier; a second gets 409 Conflict.
4. **Start:**
   ```bash
   docker compose -f docker-compose.prod.yml pull
   docker compose -f docker-compose.prod.yml up -d --wait
   docker compose -f docker-compose.prod.yml ps
   ```
5. **Register the event schemas.** The services never register them (`auto.register.schemas: false`), so they fail
   to publish until this is done; they retry by themselves afterwards. From your laptop:
   ```bash
   ssh -i ~/.ssh/hireme_vm -N -L 18081:127.0.0.1:8081 <user>@<vm-ip>   # leave it running; 18081 avoids your local 8081
   ./gradlew :common-schemas:registerSchemas -PschemaRegistryUrl=http://localhost:18081
   ```
6. Send `/start` to the bot.

First deploy done on the GCP VM on 22-23 December 2026: the images pulled without a login (public packages, with
amd64 and arm64 builds), 5 topics, 5 schemas with FULL compatibility, all 7 services up. On the new database,
every board's first poll was stored as a baseline: 10,540 jobs on 84 boards, 0 alerts (KAN-57). The bot answered
`/start`.

## 4. Deploy a new version

After a merge to `main`, CI runs, then the Images workflow pushes images tagged `latest` and the commit SHA. On the VM:

```bash
cd ~/hireme
docker compose -f docker-compose.prod.yml pull
docker compose -f docker-compose.prod.yml up -d --wait     # only changed services are recreated
```

If a schema changed, register it first (section 3, step 5).

**Going back:** set `IMAGE_TAG=<the old commit SHA>` in `.env`, then `pull` and `up -d` again. Set it back to
`latest` when the fix is out.

**Copy the compose file again** when `infra/docker-compose.prod.yml` changed in that merge.

**Once, for KAN-58 (users with their own id):** the old user records cannot be read by the new version, and are deleted.
Everybody sends `/start` and their filters again. Jobs and boards stay. The matcher and notifier must be stopped first:
a new matcher with an old notifier would send alerts to chat 0. Kafka keeps the events meanwhile.

1. Register the schemas (section 3, step 5). Old and new versions can both read the new schema.
2. On the VM:
   ```bash
   cd ~/hireme
   docker compose -f docker-compose.prod.yml pull
   docker compose -f docker-compose.prod.yml stop matcher notifier
   # Old records only: their ids are numbers (alerts have a chatId). New ones have text ids, so running it again is safe.
   docker compose -f docker-compose.prod.yml exec -T mongodb mongosh --quiet hireme --eval '
       print("users", db.users.deleteMany({ _id: { $type: "number" } }).deletedCount);
       print("subscriptions", db.subscriptions.deleteMany({ _id: { $type: "number" } }).deletedCount);
       print("alerts", db.alerts.deleteMany({ chatId: { $exists: true } }).deletedCount);
       print("apply_links", db.apply_links.deleteMany({ chatId: { $exists: true } }).deletedCount);'
   docker compose -f docker-compose.prod.yml up -d --wait
   ```
3. Send `/start` and a filter to the bot, and check that `/settings` shows it.

The same `mongosh` command clears a local database.

Going back to a version from before KAN-58: stop the matcher and notifier, delete the new user records, and only then
set `IMAGE_TAG`. The old version cannot read them, and would not start. Everybody signs up once more.

```bash
docker compose -f docker-compose.prod.yml stop matcher notifier
docker compose -f docker-compose.prod.yml exec -T mongodb mongosh --quiet hireme --eval '
    db.users.drop(); db.subscriptions.drop(); db.alerts.drop();'
```

## 5. Backups

`mongo-backup.sh` dumps the `hireme` database into a gzipped archive, checks that it is not empty, keeps 7 days,
and can copy each archive off the VM with rclone.

Nightly at 03:15 UTC (the VM's clock), with `crontab -e`. Cron needs full paths: replace `<user>`.

```text
15 3 * * * /home/<user>/hireme/mongo-backup.sh >> /home/<user>/backups/hireme/backup.log 2>&1
```

Off the VM: a backup on the same disk dies with the disk. Create a bucket, set up rclone for it
(`sudo apt install rclone`, then `rclone config`), and put `RCLONE_REMOTE=<remote>:<bucket>` at the start of the
cron line, before the script path.

- Oracle: Object Storage is in the free tier; rclone provider "Oracle Cloud Infrastructure Object Storage".
- GCP: a Cloud Storage bucket in asia-south1, storage class Standard or Nearline; rclone provider
  "Google Cloud Storage". A week of archives is a few MB, which costs almost nothing. On GCP the VM can use its
  own service account instead of a key file, if the VM's access scopes allow Storage read/write.

Check it: `crontab -l` shows the line, and `tail ~/backups/hireme/backup.log` shows one `backup OK` line per
night. Adding the line from a script instead of `crontab -e`: a new VM has no crontab yet, so
`crontab -l | grep -v ...` fails; with `set -e` that installs an EMPTY crontab. Use
`{ crontab -l 2>/dev/null | grep -v mongo-backup.sh || true; echo "<line>"; } | crontab -`.

## 6. Restore

**Prove it once, into a second database,** so a bad archive cannot touch production:

```bash
cd ~/hireme
f=$(ls -t ~/backups/hireme/hireme-*.archive.gz | head -1)
docker compose -f docker-compose.prod.yml exec -T mongodb \
    mongorestore --archive --gzip --nsFrom='hireme.*' --nsTo='restorecheck.*' < "$f"
docker compose -f docker-compose.prod.yml exec -T mongodb mongosh --quiet --eval '
    for (const c of ["jobs", "boards", "subscriptions", "alerts"])
        print(c, db.getSiblingDB("hireme")[c].countDocuments(), db.getSiblingDB("restorecheck")[c].countDocuments());
    db.getSiblingDB("restorecheck").dropDatabase()'
```

Both counts should match (a few more in `hireme` is normal if it ran since the backup). This was tested against
the local stack on 22 December 2026: jobs, boards, subscriptions and alerts all matched.

**For real**, after losing data: stop the four services so nothing writes during the restore, restore with
`--drop` (replaces each collection), then start them again:

```bash
docker compose -f docker-compose.prod.yml stop crawler differ matcher notifier
docker compose -f docker-compose.prod.yml exec -T mongodb mongorestore --archive --gzip --drop < "$f"
docker compose -f docker-compose.prod.yml start crawler differ matcher notifier
```

## Looking inside: logs and MongoDB

Nothing below is open to the internet: everything goes through SSH. On your laptop, `~/.ssh/config` gets two
entries (put the VM's IP in `HostName`, and your user and key):

```text
Host hireme-vm                      # ssh hireme-vm
    HostName <vm-ip>
    User <user>
    IdentityFile ~/.ssh/hireme_vm
    IdentitiesOnly yes
    ServerAliveInterval 60

Host hireme-tunnels                 # ssh -N hireme-tunnels   (leave it running)
    HostName <vm-ip>
    User <user>
    IdentityFile ~/.ssh/hireme_vm
    IdentitiesOnly yes
    ServerAliveInterval 60
    ExitOnForwardFailure yes
    LocalForward 9999 127.0.0.1:8080      # Dozzle
    LocalForward 27018 127.0.0.1:27017    # MongoDB (27018: your local stack uses 27017)
    LocalForward 18081 127.0.0.1:8081     # Schema Registry
```

On the VM, an alias in `~/.bashrc` saves typing the compose file every time:

```bash
alias hm='docker compose -f ~/hireme/docker-compose.prod.yml'
```

**Live logs in a browser (Dozzle):** run `ssh -N hireme-tunnels`, open <http://localhost:9999>. Every container,
live, searchable, several side by side. It reads what Docker keeps (3 x 10 MB per service) and stores nothing.
It has no login, which is why it is on the VM's loopback only; its actions and shell are turned off.

**Logs in the terminal:**

| You want | On the VM |
| --- | --- |
| Is everything up? | `hm ps` |
| Follow one or more services | `hm logs -f notifier` or `hm logs -f differ matcher` |
| The last hour | `hm logs --since 1h crawler` |
| Errors only | `hm logs --since 24h \| grep -E " (ERROR\|WARN) "` |

**MongoDB:**
- In a terminal: `ssh hireme-vm`, then `hm exec mongodb mongosh hireme`.
- From Compass or IntelliJ: run `ssh -N hireme-tunnels`, connect to `mongodb://localhost:27018/hireme`.
- It is the production database, without a password. Reading is safe; think twice before writing or deleting.

## 7. Checking that it works (the acceptance criteria)

- [ ] **The bot replies within seconds:** send `/start` and `/keywords java` to the bot.
- [ ] **Services come back after a reboot:** `sudo reboot`, wait a minute, log in, `docker compose ... ps`: all
      long-running services `Up`. (`docker kill` does not test this: Docker treats it as a manual stop, and a
      restart policy ignores manual stops.)
- [ ] **A nightly backup exists, and one restore was done:** `ls ~/backups/hireme`, and section 6.

## Known limits

- Kafka, MongoDB and Schema Registry have no passwords; safe only while nothing outside the VM can reach them.
- One VM is a single point of failure, and one broker means one copy of each Kafka message.
- On GCP, the free trial ends after 90 days and the VM is stopped. Before then: move to Oracle, upgrade to a paid
  account, or move to another provider (see the top of this page).
- After a reboot, Docker starts containers without Compose's `depends_on` order. The services retry their
  connections, so they recover, but the first minute logs connection errors.
- The services have no health endpoint (no Spring Boot Actuator), so Compose only knows that they run, not that
  they work.
- Jib 3.5.6 uses a Gradle API that Gradle 10 removes ("Task.project at execution time"). Fine on Gradle 9; check
  for a newer Jib before upgrading Gradle.
