#!/bin/sh
# Writes /etc/nginx/trusted-proxies.conf from TRUSTED_PROXIES (addresses or CIDR networks, separated by spaces or
# commas). Only those peers may name the client in X-Forwarded-For; for everyone else nginx uses the connection's own
# address. With no trusted proxies the file is empty and the header is ignored completely.
set -eu
conf=/etc/nginx/trusted-proxies.conf
: > "$conf"
set -f
for proxy in $(printf '%s' "${TRUSTED_PROXIES:-}" | tr ',' ' '); do
    case "$proxy" in
        *[!0-9a-fA-F.:/]*) echo "TRUSTED_PROXIES: '$proxy' is not an address or network" >&2; exit 1 ;;
        0.0.0.0/0 | ::/0) echo "TRUSTED_PROXIES: refusing to trust every address" >&2; exit 1 ;;
    esac
    echo "set_real_ip_from $proxy;" >> "$conf"
done
if [ -s "$conf" ]; then
    # the last address in the header that is not itself a trusted proxy
    printf 'real_ip_header X-Forwarded-For;\nreal_ip_recursive on;\n' >> "$conf"
fi
