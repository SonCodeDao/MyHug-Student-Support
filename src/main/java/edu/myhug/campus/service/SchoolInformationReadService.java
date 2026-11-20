package edu.myhug.campus.service;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.campus.domain.*;
import edu.myhug.campus.repository.*;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;
import lombok.RequiredArgsConstructor;
@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class SchoolInformationReadService {
 private final SchoolPublicationService publications;
 private final CampusRepository campuses;
 private final SchoolDirectoryService directory;
 private final KnowledgeArticleRepository knowledge;
 private static final Set<String> STOP=Set.of("truong","myhug","toi","tui","minh","ban","cho","xin","giup","co","khong","nao","nhung","cua","voi","the","nay","muon","biet","tim","xem","nguon","tai","tai lieu","phan","mem","chinh","thuc","hoc","tap","dieu","dung","nam","tuan","sap","moi","nhat","den","du","kien","ke","hoach");
 public Reply answer(SchoolQuestionPolicy.Intent intent,SessionUser user,String question){
  String q=SchoolQuestionPolicy.normalize(question),campus=campus(q,user);var sources=new ArrayList<KnowledgeArticle>();
  if(intent==SchoolQuestionPolicy.Intent.MAP)return map(campus,q);
  String kind=switch(intent){case EVENTS->"EVENT";case RESOURCES->"RESOURCE";case ROADMAP->"ROADMAP";default->"NEWS";};
  boolean allCampuses=q.contains("toan truong")||q.contains("ca hai co so")||q.contains("all campuses");
  var all=publications.list(kind,"","",kind.equals("EVENT")&&!allCampuses?campus:"");
  if(kind.equals("EVENT")){
   LocalDate today=LocalDate.now();boolean next=q.contains("tuan toi")||q.contains("tuan sau")||q.contains("next week"),current=q.contains("tuan nay");
   LocalDate from=q.contains("ngay mai")?today.plusDays(1):today,to=today.plusMonths(2);
   if(q.contains("hom nay")||q.contains("ngay mai"))to=from.plusDays(1);
   if(next||current){from=today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(next?1:0);to=from.plusWeeks(1);}
   LocalDate start=from,end=to;all=all.stream().filter(p->!p.getStartsAt().toLocalDate().isBefore(start)&&p.getStartsAt().toLocalDate().isBefore(end)&&p.getEndsAt().isAfter(LocalDateTime.now())).toList();
   if(all.isEmpty())return new Reply("Chưa có sự kiện được công bố trong khoảng bạn hỏi tại "+campusName(campus)+". Bạn có thể mở Sự kiện để kiểm tra các thời gian hoặc cơ sở khác.",List.of());
   StringBuilder text=new StringBuilder("**Sự kiện "+(allCampuses?"toàn trường":"tại "+campusName(campus))+"**\n\n");
   for(var p:all.stream().limit(5).toList()){text.append("- **").append(p.getTitle()).append("** · ").append(date(p.getStartsAt())).append("–").append(p.getEndsAt().format(DateTimeFormatter.ofPattern("HH:mm"))).append(" · ").append(directory.places(p.getCampusId()).stream().filter(l->l.getPlaceId().equals(p.getPlaceId())).map(CampusPlace::getName).findFirst().orElse(p.getPlaceId())).append(". Hạn đăng ký: ").append(date(p.getDeadline())).append(".\n");addSource(p,sources);}
   return new Reply(text+"\nMở trang sự kiện bên dưới để xem số chỗ còn lại và tự xác nhận đăng ký; nhắn trong chat chưa giữ chỗ.",sources);
  }
  if(kind.equals("ROADMAP")){
   var year=Pattern.compile("\\b20\\d{2}\\b").matcher(q);if(year.find()){int value=Integer.parseInt(year.group());all=all.stream().filter(p->p.getStartsAt().getYear()<=value&&p.getEndsAt().getYear()>=value).toList();}
   var text=new StringBuilder("**Kế hoạch phát triển MyHug**\n\n");
   for(var p:all){text.append("- **").append(p.getTitle()).append("** · ").append(p.getPhase().equals("PLANNED")?"Dự kiến":p.getPhase().equals("IN_PROGRESS")?"Đang triển khai":"Đã hoàn thành").append(" · ").append(p.getProgress()).append("% · ").append(p.getStartsAt().format(DateTimeFormatter.ofPattern("MM/yyyy"))).append("–").append(p.getEndsAt().format(DateTimeFormatter.ofPattern("MM/yyyy"))).append(" · ").append(p.getOwner()).append(".\n");addSource(p,sources);}
   if(all.isEmpty())text.append("Chưa có kế hoạch được công bố cho khoảng thời gian đó.");
   return new Reply(text+"\nCác mốc dự kiến có thể thay đổi; một hạng mục đang triển khai chưa phải dịch vụ đã hoàn thành.",sources);
  }
  if(kind.equals("RESOURCE")&&q.matches(".*(?:phan mem|bo cai|cai dat|installer|nguon tai).*$"))all=all.stream().filter(p->"SOFTWARE".equals(p.getFormat())).toList();
  var code=Pattern.compile("\\b[A-Z]{2,7}\\d{2,4}\\b").matcher(question.toUpperCase(Locale.ROOT));if(kind.equals("RESOURCE")&&code.find()){String c=code.group();all=all.stream().filter(p->c.equals(p.getCourseCode())).toList();}
  var words=Arrays.stream(q.replace("jdk","jdk temurin").split("[^a-z0-9]+")).filter(w->w.length()>2&&!STOP.contains(w)).distinct().toList();
  var scored=all.stream().map(p->Map.entry(p,score(p,words))).sorted(Map.Entry.<SchoolPublication,Integer>comparingByValue().reversed()).toList();
  int best=scored.isEmpty()?0:scored.get(0).getValue();var selected=scored.stream().filter(e->best==0||e.getValue()>0).limit(5).map(Map.Entry::getKey).toList();
  if(selected.isEmpty())return new Reply("Chưa tìm thấy tài nguyên phù hợp trong danh mục đã xuất bản. Bạn nêu mã môn hoặc tên tài liệu/phần mềm cần tìm nhé.",List.of());
  var text=new StringBuilder(kind.equals("RESOURCE")?"**Tài nguyên từ MyHug**\n\n":"**Tin mới của MyHug**\n\n");
  for(var p:selected){text.append("- **").append(p.getTitle()).append("**");if(kind.equals("RESOURCE"))text.append(" · ").append(p.getFormat()).append(p.getCourseCode()==null?"":" · "+p.getCourseCode());text.append(" — ").append(p.getSummary()).append("\n");addSource(p,sources);}
  return new Reply(text+(kind.equals("RESOURCE")?"\nMở tài nguyên bên dưới: tài liệu PDF tải từ MyHug; phần mềm dẫn đến nhà phát hành chính thức.":"\nMở bài viết bên dưới để xem thông tin đầy đủ."),sources);
 }
 private Reply map(String campus,String q){
  var rooms=directory.rooms(campus);var places=directory.places(campus);var sources=new ArrayList<KnowledgeArticle>();
  var m=Pattern.compile("\\b([abcd])-?(\\d{3})\\b").matcher(q);if(m.find()){
   String code=m.group(1).toUpperCase()+"-"+m.group(2);var room=rooms.stream().filter(r->r.getCode().equals(code)).findFirst();
   if(room.isEmpty())return new Reply("Chưa tìm thấy phòng "+code+" tại "+campusName(campus)+". Bạn kiểm tra lại cơ sở và mã phòng.",List.of());
   var r=room.get();var p=places.stream().filter(l->l.getPlaceId().equals(r.getPlaceId())).findFirst().orElseThrow();mapSource(p,sources);
   return new Reply("**Phòng "+code+" · "+campusName(campus)+"**\n\n"+p.getName()+" · Tầng "+r.getFloor()+" · "+r.getCapacity()+" chỗ.\n"+r.getEquipment()+".\n\nTừ cổng chính: "+p.getDirections()+"\nMở sơ đồ ở nguồn bên dưới để xem vị trí.",sources);
  }
  var requested=places.stream().filter(p->{String code=SchoolQuestionPolicy.normalize(p.getCode());boolean exact=Pattern.compile("\\b"+(code.length()==1?"toa\\s+":"")+Pattern.quote(code)+"\\b").matcher(q).find();return exact||Arrays.stream(SchoolQuestionPolicy.normalize(p.getName()).split(" ")).anyMatch(w->w.length()>2&&!Set.of("toa","khu","trung","tam","sinh","vien").contains(w)&&Pattern.compile("\\b"+Pattern.quote(w)+"\\b").matcher(q).find());}).limit(3).toList();
  if(requested.isEmpty())return new Reply("Sơ đồ "+campusName(campus)+" gồm các tòa A/B/C/D, thư viện LIB, hỗ trợ sinh viên HUB, thể thao SPORT, căng tin CAFE, bãi xe PARK và cổng GATE. Bạn cho mình biết mã phòng hoặc nơi cần đến nhé.",List.of());
  var text=new StringBuilder("**Vị trí tại "+campusName(campus)+"**\n\n");for(var p:requested){text.append("- **").append(p.getName()).append("**: ").append(p.getDirections()).append(" Giờ hoạt động: ").append(p.getHours()).append(".\n");mapSource(p,sources);}return new Reply(text.toString(),sources);
 }
 private String campus(String q,SessionUser user){if(q.contains("riverside")||q.contains("cs2"))return "cs2";if(q.contains("central")||q.contains("cs1"))return "cs1";return user!=null&&user.campusId()!=null?user.campusId():"cs1";}
 private String campusName(String id){return campuses.findById(id).map(c->c.getName()).orElse(id);}
 private int score(SchoolPublication p,List<String> words){String t=" "+SchoolQuestionPolicy.normalize(p.getTitle()+" "+p.getSlug()+" "+Objects.toString(p.getCourseCode(),"")).replaceAll("[^a-z0-9]+"," ")+" ";int score=0;for(String w:words)if(t.contains(" "+w+" "))score+=5;return score;}
 private String date(LocalDateTime value){return value.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));}
 private void addSource(SchoolPublication p,List<KnowledgeArticle> sources){knowledge.findFirstBySlugOrderByVersionNoDesc("myhug-web-"+p.getSlug()).filter(a->a.getStatus().equals("PUBLISHED")).ifPresent(sources::add);}
 private void mapSource(CampusPlace p,List<KnowledgeArticle> sources){knowledge.findFirstBySlugOrderByVersionNoDesc("myhug-map-"+p.getPlaceId().toLowerCase()).filter(a->a.getStatus().equals("PUBLISHED")).ifPresent(sources::add);}
 public record Reply(String text,List<KnowledgeArticle> sources){}
}
