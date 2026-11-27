package edu.myhug.service;

import java.util.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/** A snapshot of server-generated internal links, never model-provided URLs. */
public final class ChatSourceLinks {
    private static final ObjectMapper JSON=new ObjectMapper();
    private ChatSourceLinks() { }
    public static String encode(List<ChatService.Source> links){
        try{return JSON.writeValueAsString(safe(links));}catch(Exception e){throw new IllegalArgumentException("Cannot save source links",e);}
    }
    public static List<ChatService.Source> decode(String value){
        if(value==null||value.isBlank())return List.of();
        try{return safe(JSON.readValue(value,new TypeReference<List<ChatService.Source>>(){}));}catch(Exception ignored){return List.of();}
    }
    public static List<ChatService.Source> forAnswer(AssistantService.Answer answer){
        var links=new ArrayList<>(answer.links());
        answer.sources().forEach(a->links.add(new ChatService.Source(a.getTitle(),edu.myhug.campus.service.SchoolSourceLinks.url(a))));
        var unique=new LinkedHashMap<String,ChatService.Source>();safe(links).forEach(s->unique.putIfAbsent(s.url(),s));return List.copyOf(unique.values());
    }
    private static List<ChatService.Source> safe(List<ChatService.Source> links){
        if(links==null)return List.of();
        return links.stream().filter(Objects::nonNull).filter(s->s.title()!=null&&s.title().length()<=200&&s.url()!=null&&s.url().length()<=500)
            .filter(s->edu.myhug.campus.service.SchoolSourceLinks.allowed(s.url())||"/student".equals(s.url())
                    ||s.url().matches("^/student/(?:academics|guides|procedures|documents|applications|appointments|profile|enquiries|notifications)(?:\\?[^\\r\\n]*)?$")
                    ||s.url().matches("^/student/applications/[1-9][0-9]*(?:/result(?:\\.pdf)?)?$")
                    ||s.url().matches("^/student/cases/[1-9][0-9]*$"))
            .filter(s->!s.url().contains("\\")&&!s.url().matches(".*[\\p{Cntrl}].*")).limit(12).toList();
    }
}
