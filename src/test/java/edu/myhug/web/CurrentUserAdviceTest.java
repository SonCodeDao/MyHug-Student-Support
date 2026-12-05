package edu.myhug.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.myhug.repository.NotificationRepository;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class CurrentUserAdviceTest {
    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final CurrentUserAdvice advice = new CurrentUserAdvice(notifications);

    @Test
    void languageSwitchPreservesTicketAccessAndOtherQueryParameters() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/queue/ticket/12");
        request.setQueryString("access=token123&lang=vi");

        assertEquals("/queue/ticket/12?access=token123", advice.currentPath(request));
    }

    @Test
    void languageSwitchDoesNotDuplicateExistingLanguageParameter() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/services");
        request.setQueryString("page=2&lang=en&sort=name");

        assertEquals("/services?page=2&sort=name", advice.currentPath(request));
    }

    @Test
    void guestHasNoUnreadNotificationsAndLoggedInAccountGetsItsOwnCount() {
        MockHttpServletRequest guest = new MockHttpServletRequest();
        assertEquals(0, advice.unreadNotificationCount(guest));

        MockHttpServletRequest signedIn = new MockHttpServletRequest();
        signedIn.getSession()
                .setAttribute(
                        "myhugUser", new SessionUser(42L, "student", "Student", "STUDENT", "cs1"));
        when(notifications.countByAccount_AccountIdAndReadAtIsNull(42L)).thenReturn(3L);

        assertEquals(3L, advice.unreadNotificationCount(signedIn));
        verify(notifications).countByAccount_AccountIdAndReadAtIsNull(42L);
    }
}
