package edu.myhug.service;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatSourceLinksTest {
    @Test void exactRoomRouteSurvivesConversationReload(){
        var source=new ChatService.Source("Bản đồ A-202","/university/map?campus=cs2&place=cs2-A&room=A-202&floor=2&point=A-202&route=1&from=A-201");
        assertEquals(List.of(source),ChatSourceLinks.decode(ChatSourceLinks.encode(List.of(source))));
    }
    @Test void invalidAndExternalLinksCannotBecomeChatSourceCards(){
        assertTrue(ChatSourceLinks.decode("not json").isEmpty());
        for(String url:List.of("javascript:alert(1)","https://evil.example","//evil.example","/university-evil","/university/map\\evil"))
            assertTrue(ChatSourceLinks.decode(ChatSourceLinks.encode(List.of(new ChatService.Source("test",url)))).isEmpty());
    }
}
