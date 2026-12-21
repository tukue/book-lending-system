package se.lexicon.springboot_practice;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import se.lexicon.springboot_practice.entity.Book;
import se.lexicon.springboot_practice.repository.BookRepository;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
class BookSearchTests {
    @Autowired BookRepository books;
    @Autowired WebApplicationContext context;
    private MockMvc mvc;
    private final List<Long> fixtureIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        saveFixture(Book.builder().title("Search Alpha").author("Writer One").available(true).build());
        saveFixture(Book.builder().title("Search Beta").author("Writer One").available(false).build());
        saveFixture(Book.builder().title("Search Gamma").author("Writer Two").available(true).build());
        saveFixture(Book.builder().title("Search 100%_!").author("Special").available(true).build());
    }

    private void saveFixture(Book book) {
        // Repository transactions commit before MockMvc invokes the service layer.
        fixtureIds.add(books.saveAndFlush(book).getId());
    }

    @AfterEach
    void cleanUp() {
        books.deleteAllByIdInBatch(fixtureIds);
    }

    @Test
    void combinesCaseInsensitiveTrimmedFilters() throws Exception {
        mvc.perform(get("/api/books").with(user("reader"))
                .param("title", " SEARCH ").param("author", " ONE ").param("available", "false"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Search Beta"));
    }

    @Test
    void filtersBeforePaginationAndSorting() throws Exception {
        mvc.perform(get("/api/books").with(user("reader"))
                .param("title", "Search").param("author", "Writer").param("size", "1")
                .param("page", "1").param("sort", "title,desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.content[0].title").value("Search Beta"));
    }

    @Test
    void blankFiltersAreIgnoredAndWildcardsAreLiteral() throws Exception {
        mvc.perform(get("/api/books").with(user("reader"))
                .param("title", "%_!").param("author", " "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Search 100%_!"));
        mvc.perform(get("/api/books").with(user("reader")).param("title", "no such title"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void invalidAvailabilityReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/books").with(user("reader")).param("available", "invalid"))
                .andExpect(status().isBadRequest());
    }
}
