#!/bin/bash
# Helper notes for CentOS 7/8/Stream — run steps manually after review.
# Does NOT write secrets. See docs/centos-deploy.md for the full guide.

set -euo pipefail

echo "Create user/dirs (as root):"
echo "  useradd -r -s /sbin/nologin saveany || true"
echo "  mkdir -p /opt/saveany/{backend-java,data/downloads,data/meetings,logs,bin}"
echo "  mkdir -p /etc/saveany"
echo "  chown -R saveany:saveany /opt/saveany"
echo "  chmod 750 /etc/saveany"

echo
echo "Install JDK 8, ffmpeg, yt-dlp — see centos-deploy.md"
echo "Copy jar + env + systemd unit, then:"
echo "  systemctl daemon-reload"
echo "  systemctl enable --now saveany-backend"
echo "  curl -s http://127.0.0.1:8000/api/health"
