#!/bin/sh
# Runs on the server, started by deploy.cmd. It may run many times: it only does what is still missing.
set -e
cd "$(dirname "$0")/.."

site=$1
case $site in *[a-z]*) ;; *) site=$site.sslip.io ;; esac   # a certificate needs a name. 1.2.3.4.sslip.io leads to 1.2.3.4

command -v docker > /dev/null || curl -fsSL https://get.docker.com | sudo sh

random() { head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n'; }
if [ ! -f .env ]; then   # the passwords are made here and never leave the server
    umask 077
    cat > .env <<END
COMPOSE_FILE=docker-compose.yml:docker-compose.hosting.yml
SITE=$site
POSTGRES_PASSWORD=$(random)
REDIS_PASSWORD=$(random)
JWT_SECRET=$(random)
END
fi

sudo docker compose up -d --build --wait
echo "ProxAI:       https://$site"
echo "Company app:  https://$site/company"
