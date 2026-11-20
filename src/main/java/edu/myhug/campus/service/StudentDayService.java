package edu.myhug.campus.service;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import edu.myhug.academic.domain.*;
import edu.myhug.academic.service.*;
import edu.myhug.campus.domain.SchoolPublication;
import edu.myhug.domain.StudentApplication;
import edu.myhug.web.SessionUser;
import lombok.RequiredArgsConstructor;
@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class StudentDayService {
 private final AcademicReadService academics;
 private final SchoolDirectoryService directory;
 private final SchoolPublicationService publications;
 public Day load(SessionUser user,List<StudentApplication> applications){
  var academic=academics.snapshot(user,"");var tasks=new ArrayList<Task>();
  for(var item:applications.stream().sorted(Comparator.comparingInt(a->a.getStatus().equals("NEEDS_INFO")?0:1)).toList())if(Set.of("DRAFT","NEEDS_INFO").contains(item.getStatus()))tasks.add(new Task(item.getStatus().equals("NEEDS_INFO")?"Bổ sung hồ sơ "+item.getReference():"Hoàn tất bản nháp "+item.getReference(),item.getStatus().equals("NEEDS_INFO")?Objects.toString(item.getResultNote(),"Kiểm tra yêu cầu từ nhân viên."):"Bản nháp chưa được gửi cho nhà trường.","/student/applications/"+item.getApplicationId()));
  academic.charges().stream().filter(c->c.getAmount().compareTo(c.getPaidAmount())>0).forEach(c->tasks.add(0,new Task("Học phí "+c.getTermId()+" · hạn "+c.getDueOn().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")),AcademicReadService.money(c.getAmount().subtract(c.getPaidAmount()))+" còn phải đóng. Kiểm tra hoặc gửi đề nghị gia hạn nếu cần.","/student/academics?view=fees")));
  var lessons=academic.sessions().stream().filter(s->s.getStartsAt().isAfter(LocalDateTime.now())).limit(2).toList();
  var codes=academic.ownCourses().stream().map(AcademicCourse::getCourseCode).collect(java.util.stream.Collectors.toSet());
  var resources=publications.list("RESOURCE","","","").stream().filter(p->p.getCourseCode()==null||codes.contains(p.getCourseCode())).limit(4).toList();
  var events=publications.myEvents(user).stream().filter(p->p.getEndsAt().isAfter(LocalDateTime.now())).limit(3).toList();
  return new Day(academic,lessons,directory.roomViews(user.campusId()),List.copyOf(tasks),resources,events,publications.list("NEWS","","",user.campusId()).stream().limit(3).toList());
 }
 public record Task(String title,String description,String url){}
 public record Day(AcademicReadService.Snapshot academic,List<AcademicSession> lessons,Map<String,SchoolDirectoryService.RoomView> rooms,List<Task> tasks,List<SchoolPublication> resources,List<SchoolPublication> events,List<SchoolPublication> news){}
}
