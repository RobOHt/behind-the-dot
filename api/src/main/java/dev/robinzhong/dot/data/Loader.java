package dev.robinzhong.dot.data;

import static dev.robinzhong.dot.data.jooq.Tables.STAY;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.zip.GZIPInputStream;
import org.jooq.DSLContext;
import org.postgresql.PGConnection;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.stereotype.Component;

/**
 * Fills an empty database from the files in data/. One transaction, so a stopped load leaves nothing behind. It runs
 * after the changelog and before the port opens, so nobody ever sees half of the patients.
 */
@Component
@DependsOnDatabaseInitialization
class Loader implements SmartInitializingSingleton {

    private final DSLContext db;
    private final Path data;

    Loader(DSLContext db, @Value("${dot.data}") String data) {
        this.db = db;
        this.data = Path.of(data);
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (db.fetchExists(STAY)) return;
        db.connection(connection -> {
            connection.setAutoCommit(false);
            try {
                load(connection);
                connection.commit();
            } catch (SQLException | IOException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
            try (var s = connection.createStatement()) {
                s.execute("vacuum (freeze, analyze) stay, prediction, outcome");
            }
        });
    }

    private void load(Connection connection) throws SQLException, IOException {
        try (var s = connection.createStatement()) {
            s.execute("""
                    create temporary table calendar (id int, cohort smallint, source_id int, minute int, feed int,
                                                     site char(1), hours int, onset int) on commit drop""");
            copy(connection, "calendar", "calendar.csv.gz");
            s.execute("""
                    insert into stay (id, cohort_id, source_site, source_id, admitted_at)
                    select k.id, k.cohort, k.site, k.source_id, c.starts_at + k.minute * interval '1 minute'
                    from calendar k join cohort c on c.id = k.cohort order by k.id""");
            s.execute("""
                    insert into outcome (stay_id, onset_hour, known_at)
                    select k.id, k.onset, s.admitted_at + coalesce(k.onset, k.hours) * interval '1 hour'
                    from calendar k join stay s on s.id = k.id order by k.id""");
            copy(connection, "prediction (stay_id, hour, score)", "scores.csv.gz");
        }
    }

    private void copy(Connection connection, String table, String file) throws SQLException, IOException {
        try (InputStream in = new GZIPInputStream(Files.newInputStream(data.resolve(file)))) {
            connection.unwrap(PGConnection.class).getCopyAPI().copyIn("copy " + table + " from stdin (format csv, header)", in);
        }
    }
}
