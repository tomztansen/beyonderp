#!/usr/bin/env bash
# Salin FILE template report (Jasper .jrxml + subreport, Stimulsoft .mrt) dari LIVE ke DEV.
# Hanya file. Tabel meta_report / meta_report_param / dst. TIDAK ikut (lihat catatan di bawah).
#
# Dijalankan dari PC (Git Bash) dengan kunci ~/.ssh/grp_deploy:
#   1. tarik /var/grp/uploads/{jasper,stimulsoft} dari LIVE (baca saja, folder _trash dilewati)
#   2. kirim tar-nya ke /tmp di DEV
#   3. cetak perintah yang harus dijalankan di server DEV sebagai root (user deploy tidak boleh
#      menulis ke /var/grp/uploads, jadi langkah terakhir memang di tangan Anda)
#
# Pakai:      bash scripts/sync-report-files-live-ke-dev.sh
# Uji tarik:  PULL_ONLY=1 bash scripts/sync-report-files-live-ke-dev.sh   (tidak menyentuh DEV)
#
# Aman diulang: yang ditimpa di DEV hanya file bernama sama; file yang hanya ada di DEV tidak dihapus.
# Template di-cache aplikasi berdasarkan path+mtime, jadi aplikasi TIDAK perlu di-restart.
# Catatan: report baru baru bisa dijalankan di DEV bila barisnya juga ada di meta_report DEV.
set -euo pipefail

KEY="${KEY:-$HOME/.ssh/grp_deploy}"
LIVE="${LIVE:-deploy@172.16.0.96}"
DEV="${DEV:-deploy@172.16.0.151}"
BASE=/var/grp/uploads
TS="$(date +%Y%m%d-%H%M%S)"
LOCAL_TAR="${TMPDIR:-/tmp}/report-files-$TS.tar"
REMOTE_TAR="/tmp/report-files-$TS.tar"
SSH="ssh -i $KEY -o BatchMode=yes -o ConnectTimeout=10"

echo "1/3 Menarik template dari LIVE ($LIVE:$BASE) ..."
$SSH "$LIVE" "cd $BASE && tar --exclude=_trash -cf - jasper stimulsoft" > "$LOCAL_TAR"

# Hitung isi arsip; arsip kosong/rusak = berhenti sebelum menyentuh DEV
FILES="$(tar -tf "$LOCAL_TAR" | grep -v '/$' || true)"
N="$(printf '%s\n' "$FILES" | grep -c . || true)"
if [ "$N" -lt 1 ]; then
  echo "GAGAL: arsip dari LIVE kosong." >&2
  rm -f "$LOCAL_TAR"
  exit 1
fi
echo "    $N file, $(wc -c < "$LOCAL_TAR") byte:"
printf '%s\n' "$FILES" | sed 's/.*\.//' | sort | uniq -c | sed 's/^/      /'
echo "    arsip lokal: $LOCAL_TAR"

if [ "${PULL_ONLY:-}" = "1" ]; then
  echo "PULL_ONLY=1: DEV tidak disentuh."
  exit 0
fi

echo "2/3 Mengirim ke DEV ($DEV:$REMOTE_TAR) ..."
$SSH "$DEV" "cat > $REMOTE_TAR" < "$LOCAL_TAR"
LOCAL_SIZE="$(wc -c < "$LOCAL_TAR" | tr -d ' ')"
REMOTE_SIZE="$($SSH "$DEV" "wc -c < $REMOTE_TAR" | tr -d ' ')"
if [ "$LOCAL_SIZE" != "$REMOTE_SIZE" ]; then
  echo "GAGAL: ukuran di DEV ($REMOTE_SIZE) beda dengan lokal ($LOCAL_SIZE). Ulangi." >&2
  exit 1
fi

cat <<EOF

3/3 Di server DEV (172.16.0.151), jalankan sebagai root (awali 'sudo' bila bukan root):

  tar -cf /tmp/report-files-backup-$TS.tar -C $BASE jasper stimulsoft
  sudo -u grp tar -xf $REMOTE_TAR -C $BASE --no-same-owner --no-same-permissions
  ls -l $BASE/jasper | head
  rm $REMOTE_TAR

Perintah pertama = cadangan isi DEV sekarang (rollback: tar -xf /tmp/report-files-backup-$TS.tar -C $BASE).
Perintah kedua mengisi sebagai user 'grp' supaya pemilik file benar.
EOF
