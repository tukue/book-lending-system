package se.lexicon.springboot_practice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import se.lexicon.springboot_practice.service.BorrowService;
import se.lexicon.springboot_practice.exception.BookNotAvailableException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.security.user.password=test-password-only")
class BorrowApiTests {
    @Autowired WebApplicationContext context;
    @MockitoBean BorrowService lending;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void optimisticConflictReturns409WithoutInternalDetails() throws Exception {
        when(lending.borrowBook(any())).thenThrow(new OptimisticLockingFailureException("internal SQL detail"));
        mvc.perform(post("/api/borrow").with(user("staff").roles("LIBRARIAN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1,\"memberId\":2,\"borrowDays\":7}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("The book was modified by another request; reload and try again"));
    }

    @Test
    void unavailableBookReturns409() throws Exception {
        when(lending.borrowBook(any())).thenThrow(new BookNotAvailableException("Book is unavailable"));
        mvc.perform(post("/api/borrow").with(user("staff").roles("LIBRARIAN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1,\"memberId\":2,\"borrowDays\":7}"))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidBorrowRequestsNeverReachService() throws Exception {
        for (String body : new String[]{"{}", "{\"bookId\":0,\"memberId\":-1,\"borrowDays\":0}",
                "{\"bookId\":1,\"memberId\":2,\"borrowDays\":366}"}) {
            mvc.perform(post("/api/borrow").with(user("staff").roles("LIBRARIAN")).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(lending);
    }

    @Test
    void missingOrNullDurationWithValidIdsReportsDurationError() throws Exception {
        for (String body : new String[]{"{\"bookId\":1,\"memberId\":2}",
                "{\"bookId\":1,\"memberId\":2,\"borrowDays\":null}"}) {
            mvc.perform(post("/api/borrow").with(user("staff").roles("LIBRARIAN")).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.borrowDays").isString())
                    .andExpect(jsonPath("$.bookId").doesNotExist())
                    .andExpect(jsonPath("$.memberId").doesNotExist());
        }
        verifyNoInteractions(lending);
    }

    @Test
    void durationBoundariesReachService() throws Exception {
        for (int days : new int[]{1, 365}) {
            mvc.perform(post("/api/borrow").with(user("staff").roles("LIBRARIAN")).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"bookId\":1,\"memberId\":2,\"borrowDays\":%d}".formatted(days)))
                    .andExpect(status().isOk());
            verify(lending).borrowBook(org.mockito.ArgumentMatchers.argThat(request ->
                    request.getBorrowDays() == days));
        }
    }

    @Test
    void anonymousAndOrdinaryUsersCannotDeleteBooks() throws Exception {
        mvc.perform(delete("/api/books/1").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/books/1").with(user("reader")).with(csrf())).andExpect(status().isForbidden());
    }
}
