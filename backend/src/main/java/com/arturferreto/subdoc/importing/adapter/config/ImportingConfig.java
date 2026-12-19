package com.arturferreto.subdoc.importing.adapter.config;

import com.arturferreto.subdoc.academic.application.ManageAcademicTerms;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents;
import com.arturferreto.subdoc.academic.application.ManageClasses;
import com.arturferreto.subdoc.academic.application.ManageCourses;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings;
import com.arturferreto.subdoc.academic.application.ManageSubjects;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.identity.application.CreateUser;
import com.arturferreto.subdoc.identity.application.UpdateUser;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.importing.application.CalendarImporter;
import com.arturferreto.subdoc.importing.application.ClassesImporter;
import com.arturferreto.subdoc.importing.application.CoursesImporter;
import com.arturferreto.subdoc.importing.application.LegacyImporter;
import com.arturferreto.subdoc.importing.application.ManageImports;
import com.arturferreto.subdoc.importing.application.OfferingsImporter;
import com.arturferreto.subdoc.importing.application.SchedulesImporter;
import com.arturferreto.subdoc.importing.application.SubjectsImporter;
import com.arturferreto.subdoc.importing.application.TimeSlotsImporter;
import com.arturferreto.subdoc.importing.application.UsersImporter;
import com.arturferreto.subdoc.importing.application.port.ImportStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ImportingConfig {

  @Bean
  ManageImports manageImports(
      ImportStore store,
      IdentityStore identity,
      EmailDomainPolicy domainPolicy,
      CreateUser createUser,
      UpdateUser updateUser,
      AcademicStore academic,
      ManageCourses courses,
      ManageSubjects subjects,
      ManageTimeSlots timeSlots,
      ManageAcademicTerms terms,
      ManageCalendarEvents events,
      ManageClasses classes,
      ManageSubjectOfferings offerings,
      ManageTeachingSchedules schedules,
      SubstitutionStore substitutions,
      Clock clock) {
    return new ManageImports(
        store,
        List.of(
            new UsersImporter(identity, domainPolicy, createUser, updateUser, clock),
            new CoursesImporter(academic, courses, clock),
            new SubjectsImporter(academic, subjects, clock),
            new TimeSlotsImporter(academic, timeSlots, clock),
            new CalendarImporter(academic, terms, events, clock),
            new ClassesImporter(academic, identity, classes, clock),
            new OfferingsImporter(academic, identity, offerings, clock),
            new SchedulesImporter(academic, identity, schedules, clock),
            new LegacyImporter(academic, identity, substitutions, clock)),
        clock);
  }
}
