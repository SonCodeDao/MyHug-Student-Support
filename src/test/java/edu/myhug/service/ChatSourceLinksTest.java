package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.List;

class ChatSourceLinksTest {
    @Test
    void exactRoomRouteSurvivesConversationReload() {
        var source =
                new ChatService.Source(
                        "Bản đồ A-202",
                        "/university/map?campus=cs2&place=cs2-A&room=A-202&floor=2&point=A-202&route=1&from=A-201");
        assertEquals(
                List.of(source), ChatSourceLinks.decode(ChatSourceLinks.encode(List.of(source))));
    }

    @Test
    void invalidAndExternalLinksCannotBecomeChatSourceCards() {
        assertTrue(ChatSourceLinks.decode("not json").isEmpty());
        for (String url :
                List.of(
                        "javascript:alert(1)",
                        "https://evil.example",
                        "//evil.example",
                        "/university-evil",
                        "/university/map\\evil"))
            assertTrue(
                    ChatSourceLinks.decode(
                                    ChatSourceLinks.encode(
                                            List.of(new ChatService.Source("test", url))))
                            .isEmpty());
    }

    @Test
    void onlyApprovedReadRoutesAndOfficialSoftwareHostsAreAllowed() {
        for (String url :
                List.of(
                        "/student/applications/7/result.pdf",
                        "/student/applications/7",
                        "/student/procedures?q=confirm",
                        "https://www.eclipse.org/downloads/packages/"))
            assertEquals(
                    1,
                    ChatSourceLinks.decode(
                                    ChatSourceLinks.encode(
                                            List.of(new ChatService.Source("Mở", url))))
                            .size());
        for (String url :
                List.of(
                        "/student/applications/7/cancel",
                        "/admin/workspace",
                        "https://www.eclipse.org.evil.example/download"))
            assertTrue(
                    ChatSourceLinks.decode(
                                    ChatSourceLinks.encode(
                                            List.of(new ChatService.Source("Mở", url))))
                            .isEmpty());
    }
}
