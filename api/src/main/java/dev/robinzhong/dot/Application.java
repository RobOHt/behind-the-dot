package dev.robinzhong.dot;

import dev.robinzhong.dot.engine.Pool;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

    /** The recorded stays, in memory, for the replays. */
    @Bean
    Pool pool(@Value("${dot.data}") String data) throws IOException {
        try (var in = Files.newInputStream(Path.of(data, "stays.csv.gz"))) {
            return Pool.read(in);
        }
    }
}
