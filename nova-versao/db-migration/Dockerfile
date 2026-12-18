FROM postgres:18

WORKDIR /migration
COPY migrate.sh /migration/migrate.sh
RUN chmod 0755 /migration/migrate.sh

ENTRYPOINT ["/migration/migrate.sh"]
