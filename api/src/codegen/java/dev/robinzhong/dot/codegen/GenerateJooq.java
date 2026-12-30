package dev.robinzhong.dot.codegen;

import java.nio.file.Path;
import java.sql.DriverManager;
import liquibase.Liquibase;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.DirectoryResourceAccessor;
import org.jooq.codegen.GenerationTool;
import org.jooq.meta.jaxb.*;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Applies the changelog to an empty Postgres and writes the jOOQ classes for what is in it afterwards. */
public class GenerateJooq {
    public static void main(String[] args) throws Exception {
        try (var postgres = new PostgreSQLContainer("postgres:17-alpine")) {
            postgres.start();
            try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                var database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));
                new Liquibase("db/changelog.yaml", new DirectoryResourceAccessor(Path.of(args[0])), database).update("");
            }
            GenerationTool.generate(new Configuration()
                    .withJdbc(new Jdbc().withUrl(postgres.getJdbcUrl()).withUser(postgres.getUsername()).withPassword(postgres.getPassword()))
                    .withGenerator(new Generator()
                            .withDatabase(new Database().withInputSchema("public").withExcludes("databasechangelog.*").withOutputSchemaToDefault(true))
                            .withGenerate(new Generate().withRecords(true).withPojos(false).withGeneratedAnnotation(false))
                            .withTarget(new Target().withPackageName("dev.robinzhong.dot.data.jooq").withDirectory(args[1]))));
        }
    }
}
