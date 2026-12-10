#!/bin/sh
set -eu
umask 077
printf 'requirepass %s\n' "$REDIS_PASSWORD" > /tmp/redis-auth.conf
exec redis-server /usr/local/etc/redis/redis.conf
