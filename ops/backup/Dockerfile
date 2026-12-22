ARG POSTGRES_MAJOR=16
FROM postgres:${POSTGRES_MAJOR}-alpine
RUN addgroup -S -g 10001 dims && adduser -S -D -u 10001 -G dims dims \
    && mkdir -p /var/backups/dims /var/dims/uploads /var/dims/reports \
    && chown -R dims:dims /var/backups/dims /var/dims \
    && mkdir -p /etc/dims/cron
COPY --chmod=755 backup restore start /usr/local/bin/
COPY --chmod=600 schedule /etc/dims/cron/dims
ENV PGHOST=db PGUSER=casebook PGDATABASE=casebook PGCONNECT_TIMEOUT=8 TZ=UTC
ENTRYPOINT ["/usr/local/bin/start"]
