package com.qilinfish.website.repository;

import com.qilinfish.website.model.LandingDemoModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** landing-page B15, F1: the product page's demo files are read once at start-up; a missing or broken file stops the site and is named. */
class LandingDemoRepositoryTest {

    static final Path REAL = Path.of("src/main/resources/landing");

    @TempDir
    Path dir;

    @BeforeEach
    void copyTheRealFiles() throws IOException {
        for (String name : LandingDemoRepository.NAMES) {
            for (String lang : new String[] { "zh", "en" }) {
                Files.copy(REAL.resolve(name + "-" + lang + ".json"), dir.resolve(name + "-" + lang + ".json"));
            }
        }
    }

    LandingDemoRepository load() {
        return new LandingDemoRepository(new DefaultResourceLoader(), dir.toUri().toString());
    }

    @Test
    void theRealFilesLoadAndEachLanguageHasItsOwn() {
        LandingDemoRepository demos = new LandingDemoRepository(new DefaultResourceLoader(), "classpath:landing/");
        // B5: the English learning demo is another, English learning record
        assertThat(demos.find("learning", false).rows()).extracting(LandingDemoModel.Row::id).containsExactly("E4", "E6", "E5", "E1");
        assertThat(demos.find("learning", true).rows()).extracting(LandingDemoModel.Row::id).containsExactly("E3", "E4", "E5", "E7");
        // B6: the Data zone shows both files at once
        assertThat(demos.find("data", false).compare()).isTrue();
        assertThat(demos.find("data", true).compare()).isTrue();
        assertThat(demos.find("learning", false).compare()).isFalse();
        // W9: two demos; the Brainstorming zone demo and its files are gone
        assertThat(LandingDemoRepository.NAMES).containsExactly("learning", "data");
        assertThat(REAL.resolve("brainstorm-zh.json")).doesNotExist();
        assertThat(REAL.resolve("brainstorm-en.json")).doesNotExist();
        assertThat(load()).isNotNull();
    }

    @Test
    void aMissingFileStopsStartUpAndIsNamed() throws IOException {
        Files.delete(dir.resolve("data-en.json"));
        assertThatThrownBy(this::load)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("/products/content demo files")
            .hasMessageContaining("data-en.json: not found")
            .hasMessageNotContaining("data-zh.json");
    }

    @Test
    void everyBrokenFileIsNamed() throws IOException {
        Files.writeString(dir.resolve("learning-zh.json"), "{ \"title\": ", StandardCharsets.UTF_8);                      // not JSON
        Files.writeString(dir.resolve("data-en.json"), "{ \"title\": \"t\", \"rows\": [] }", StandardCharsets.UTF_8);        // no rows
        Path data = dir.resolve("data-zh.json");
        Files.writeString(data, Files.readString(data, StandardCharsets.UTF_8).replaceFirst("\\{", "{ \"placeholder\": true,"), StandardCharsets.UTF_8);
        assertThatThrownBy(this::load)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContainingAll("learning-zh.json: ", "data-en.json: no rows", "data-zh.json: ")
            .hasMessageNotContaining("learning-en.json")
            .hasMessageContaining("placeholder");   // a field the model does not know is named
    }
}
