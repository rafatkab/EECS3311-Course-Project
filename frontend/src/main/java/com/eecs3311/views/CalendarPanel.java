package com.eecs3311.views;

import com.eecs3311.course.*;
import com.eecs3311.course.CalendarData.*;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.timepicker.TimePicker;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.textfield.TextField;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Dashboard calendar; escaped Flow text, asynchronous API calls, explicit time-zone conversion. */
public class CalendarPanel extends Div {
    private final CourseApi api;
    private final Executor executor;
    private final Consumer<Course> openCourse;
    private final Div controls=new Div(), display=new Div(), agenda=new Div();
    private final Paragraph error=new Paragraph(), zoneLabel=new Paragraph();
    private final Span progress=new Span();
    private final H2 heading=new H2();
    private final Select<String> view=new Select<>(), type=new Select<>();
    private final ComboBox<Course> filter=new ComboBox<>("Filter by course"), course=new ComboBox<>("Course");
    private final ComboBox<QuizData.Saved> quiz=new ComboBox<>("Saved quiz (optional)");
    private final DatePicker date=new DatePicker("Display date"), startDate=new DatePicker("Event start date"), endDate=new DatePicker("Event end date");
    private final TimePicker startTime=new TimePicker("Start time"), endTime=new TimePicker("End time");
    private final TextField title=new TextField("Event title");
    private ZoneId zone=ZoneId.of("UTC");
    private State state;
    private boolean ready;
    private LocalDate selectedDay;
    public CalendarPanel(CourseApi api,Executor executor,Runnable back,Consumer<Course> openCourse) {
        this.api=api;this.executor=executor;this.openCourse=openCourse;
        setId("calendar");addClassName("calendar-panel");getStyle().set("min-width","0").set("width","100%");
        var backButton=new Button("Back to courses",e -> back.run());backButton.setId("calendar-back");
        add(backButton,new H1("Calendar"),new Paragraph("Course dates, deadlines, quizzes, and your saved study sessions."));
        error.addClassName("error-message");error.setId("calendar-error");error.getElement().setAttribute("role","alert");
        progress.setId("calendar-progress");progress.getElement().setAttribute("role","status");
        view.setLabel("View");view.setItems("Month","Week","Agenda");view.setValue("Month");view.setId("calendar-view");
        date.setValue(LocalDate.now(zone));date.setId("calendar-date");date.setLocale(Locale.CANADA);
        filter.setItemLabelGenerator(Course::name);filter.setClearButtonVisible(true);filter.setPlaceholder("All courses");filter.setId("calendar-course-filter");
        Button previous=new Button("Previous",e -> move(-1)), next=new Button("Next",e -> move(1)), today=new Button("Today",e -> date.setValue(LocalDate.now(zone)));
        previous.setId("calendar-previous");next.setId("calendar-next");today.setId("calendar-today");
        Button refresh=new Button("Refresh calendar",e -> reload());refresh.setId("calendar-refresh");
        Div toolbar=new Div(previous,today,next,date,view,filter,refresh);toolbar.addClassName("calendar-toolbar");
        controls.add(toolbar,heading,zoneLabel,display,agenda,form());controls.setId("calendar-controls");
        add(progress,error,controls);
        date.addValueChangeListener(e -> { if(ready && e.getValue()!=null) { selectedDay=null;reload(); } });
        view.addValueChangeListener(e -> { if(ready) {selectedDay=null;reload();} });
        filter.addValueChangeListener(e -> { if(ready) reload(); });
        addAttachListener(e -> { if(!ready) {ready=true;reload();} });
    }
    private Details form() {
        type.setLabel("Event type");type.setItems("BUSY","EXAM","QUIZ","ASSIGNMENT","DEADLINE");type.setValue("ASSIGNMENT");type.setId("calendar-event-type");
        course.setId("calendar-event-course");course.setItemLabelGenerator(Course::name);course.setRequiredIndicatorVisible(true);
        title.setId("calendar-event-title");title.setMaxLength(120);title.setRequiredIndicatorVisible(true);
        title.setValueChangeMode(com.vaadin.flow.data.value.ValueChangeMode.EAGER);
        startDate.setId("calendar-event-start-date");endDate.setId("calendar-event-end-date");startDate.setValue(date.getValue());endDate.setValue(date.getValue());
        startTime.setId("calendar-event-start-time");endTime.setId("calendar-event-end-time");startTime.setValue(LocalTime.of(9,0));endTime.setValue(LocalTime.of(10,0));
        quiz.setId("calendar-event-quiz");quiz.setVisible(false);quiz.setClearButtonVisible(true);
        quiz.setItemLabelGenerator(q -> q.createdAt().atZone(zone).toLocalDate()+" · "+q.questionCount()+" questions · "+q.resourceId().toString().substring(0,8));
        course.addValueChangeListener(e -> {quiz.clear();quiz.setItems(List.of());if(e.getValue()!=null && "QUIZ".equals(type.getValue())) loadQuizzes(e.getValue());});
        type.addValueChangeListener(e -> {
            quiz.setVisible("QUIZ".equals(e.getValue()));quiz.clear();
            if("QUIZ".equals(e.getValue()) && !course.isEmpty()) loadQuizzes(course.getValue());
        });
        Button save=new Button("Save calendar event",e -> save());save.setId("calendar-save-event");
        Div fields=new Div(course,type,title,startDate,startTime,endDate,endTime,quiz);fields.addClassName("calendar-form");
        return new Details("Add or schedule an event",new Div(new Paragraph("Times use the calendar time zone. Choose a saved quiz to schedule or reschedule it. Leave it empty for a manual quiz event."),fields,save));
    }
    private void loadQuizzes(Course selected) {
        run(()->api.quizzes(selected.courseId(),null),items -> quiz.setItems(items),"Loading saved quizzes…");
    }
    private void save() {
        try {
            if(course.isEmpty() || title.getValue().isBlank() || startDate.isEmpty() || endDate.isEmpty() || startTime.isEmpty() || endTime.isEmpty()
                    || startDate.isInvalid() || endDate.isInvalid() || startTime.isInvalid() || endTime.isInvalid()) throw new IllegalArgumentException("Choose a course, title, and valid dates and times.");
            Instant start=instant(startDate.getValue(),startTime.getValue()),end=instant(endDate.getValue(),endTime.getValue());
            if(!end.isAfter(start)) throw new IllegalArgumentException("The end must be after the start.");
            var input=new CalendarData.Input(course.getValue().courseId(),type.getValue(),title.getValue(),start,end,quiz.isEmpty()?null:quiz.getValue().resourceId());
            run(()-> {api.addCalendarEvent(input);return load();},result -> {title.clear();show(result);},"Saving calendar event…");
        } catch(IllegalArgumentException failure) {error.setText(failure.getMessage());}
    }
    private Instant instant(LocalDate day,LocalTime time) {
        var local=day.atTime(time);
        if(zone.getRules().getValidOffsets(local).size()!=1) throw new IllegalArgumentException("That local time is missing or ambiguous because of daylight saving. Choose another time.");
        return local.atZone(zone).toInstant();
    }
    private LocalDate anchor() {return date.getValue()==null?LocalDate.now(zone):date.getValue();}
    private void move(int delta) {date.setValue("Week".equals(view.getValue())?anchor().plusWeeks(delta):anchor().plusMonths(delta));}
    private LocalDate first() {return "Week".equals(view.getValue())?anchor().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)):anchor().withDayOfMonth(1);}
    private LocalDate last() {return "Week".equals(view.getValue())?first().plusDays(7):first().plusMonths(1);}
    private State load() {
        UUID id=filter.isEmpty()?null:filter.getValue().courseId();
        var result=api.calendar(first().atStartOfDay(zone).toInstant(),last().atStartOfDay(zone).toInstant(),id);
        var actual=ZoneId.of(result.zoneId());
        if(!actual.equals(zone)) result=api.calendar(first().atStartOfDay(actual).toInstant(),last().atStartOfDay(actual).toInstant(),id);
        return result;
    }
    private void reload() {run(this::load,this::show,"Loading calendar…");}
    private void show(State value) {
        boolean initial=state==null;state=value;zone=ZoneId.of(value.zoneId());
        if(initial) {filter.setItems(value.courses());course.setItems(value.courses());}
        heading.setText("Week".equals(view.getValue())?first()+" – "+last().minusDays(1):first().format(DateTimeFormatter.ofPattern("MMMM uuuu",Locale.CANADA)));
        zoneLabel.setText("Time zone: "+zone+". Change it in your study profile. Course dates are date markers; timed events reserve study time.");
        display.removeAll();agenda.removeAll();
        if(!"Agenda".equals(view.getValue())) grid();
        renderAgenda(selectedDay);
    }
    private List<Event> on(LocalDate day) {
        Instant start=day.atStartOfDay(zone).toInstant(),end=day.plusDays(1).atStartOfDay(zone).toInstant();
        return state.events().stream().filter(e -> e.startTime().isBefore(end)&&e.endTime().isAfter(start)).toList();
    }
    private void grid() {
        Div grid=new Div();grid.addClassName("calendar-grid");grid.setId("calendar-grid");
        for(String day:List.of("Mon","Tue","Wed","Thu","Fri","Sat","Sun")) grid.add(new Span(day));
        LocalDate start=first().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate finish=last().minusDays(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).plusDays(1);
        for(LocalDate current=start;current.isBefore(finish);current=current.plusDays(1)) {
            LocalDate day=current;List<Event> events=on(day);
            Button select=new Button(Integer.toString(day.getDayOfMonth()),e -> {
                if(day.isBefore(first())||!day.isBefore(last())) {date.setValue(day);return;}
                selectedDay=day;agenda.removeAll();renderAgenda(day);
            });
            select.setId("calendar-day-"+day);select.setAriaLabel(day+", "+events.size()+" events");
            Div cell=new Div(select);cell.addClassName("calendar-day");
            if(day.isBefore(first())||!day.isBefore(last())) cell.addClassName("calendar-outside");
            if(day.equals(LocalDate.now(zone))) cell.addClassName("calendar-current");
            if(!events.isEmpty()) {Span count=new Span(events.size()+ (events.size()==1?" event":" events"));count.addClassName("calendar-day-count");cell.add(count);}
            for(var event:events.stream().limit(2).toList()) {Span label=new Span(event.title());label.addClassName("calendar-day-title");cell.add(label);}
            grid.add(cell);
        }
        display.add(grid);
    }
    private void renderAgenda(LocalDate day) {
        var events=day==null?state.events():on(day);
        agenda.add(new H3(day==null?"Events in this period":"Events on "+day));
        if(day!=null) agenda.add(new Button("Show all events in period",e -> {selectedDay=null;agenda.removeAll();renderAgenda(null);}));
        if(events.isEmpty()) agenda.add(new Paragraph("No events in this period."));
        for(var event:events) {
            var owned=state.courses().stream().filter(c -> c.courseId().equals(event.courseId())).findFirst();
            String courseName=owned.map(Course::name).orElse("Course");
            String when=event.dateMarker()?event.startTime().atZone(zone).toLocalDate()+" · Date marker":event.startTime().atZone(zone).format(DateTimeFormatter.ofPattern("MMM d, uuuu HH:mm z"))+" – "+event.endTime().atZone(zone).format(DateTimeFormatter.ofPattern("MMM d, HH:mm z"));
            Div row=new Div(new H4(event.title()),new Paragraph(courseName+" · "+event.type()),new Paragraph(when));
            boolean studyConflict=!event.dateMarker() && state.events().stream().anyMatch(other -> !other.dateMarker()
                    && event.type().equals("STUDY")!=other.type().equals("STUDY")
                    && event.startTime().isBefore(other.endTime()) && event.endTime().isAfter(other.startTime()));
            if(studyConflict) row.add(new Paragraph("Overlaps a saved study session or commitment. Regenerate the affected course's study plan to update its sessions."));
            row.addClassName("calendar-event");row.getElement().setAttribute("data-event-id",event.eventId().toString());row.getElement().setAttribute("data-source",event.sourceKind());
            if(event.removable()) {
                Button remove=new Button("QUIZ".equals(event.sourceKind())?"Unschedule quiz":"Remove event",e -> run(()-> {api.removeCalendarEvent(event.eventId());return load();},this::show,"Removing calendar event…"));
                remove.setAriaLabel(("QUIZ".equals(event.sourceKind())?"Unschedule quiz ":"Remove event ")+event.title());row.add(remove);
            } else row.add(new Paragraph(event.dateMarker()?"Managed by the course.":"Generated study session. Regenerate the course's study plan to replace it."));
            owned.ifPresent(c -> row.add(new Button("Open course",e -> openCourse.accept(c))));
            agenda.add(row);
        }
    }
    private <T> void run(Callable<T> task,Consumer<T> success,String message) {
        UI ui=getUI().orElse(null);if(ui==null)return;
        controls.getElement().setAttribute("inert",true);progress.setText(message);error.setText("");
        CompletableFuture.supplyAsync(()-> {try{return task.call();}catch(Exception failure){throw new CompletionException(failure);}},executor)
                .whenComplete((result,failure)->ui.access(()-> {
                    if(!isAttached())return;
                    controls.getElement().removeAttribute("inert");progress.setText("");
                    if(failure!=null) {Throwable cause=failure;while(cause.getCause()!=null)cause=cause.getCause();error.setText(cause.getMessage()==null?"Calendar request failed. Refresh to retry.":cause.getMessage());}
                    else success.accept(result);
                }));
    }
}
