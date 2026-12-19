package com.arturferreto.subdoc.academic.adapter.config;

import com.arturferreto.subdoc.academic.application.GetRecordDeactivationImpact;
import com.arturferreto.subdoc.academic.application.ListTeacherScheduleOccurrences;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents;
import com.arturferreto.subdoc.academic.application.ManageClasses;
import com.arturferreto.subdoc.academic.application.ManageCourses;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings;
import com.arturferreto.subdoc.academic.application.ManageSubjects;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class AcademicConfig {

  @Bean
  ManageCourses manageCourses(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    return new ManageCourses(store, substitutions, clock);
  }

  @Bean
  ManageClasses manageClasses(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    return new ManageClasses(store, substitutions, clock);
  }

  @Bean
  ManageSubjects manageSubjects(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    return new ManageSubjects(store, substitutions, clock);
  }

  @Bean
  ManageSubjectOfferings manageSubjectOfferings(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    return new ManageSubjectOfferings(store, substitutions, clock);
  }

  @Bean
  ManageTimeSlots manageTimeSlots(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    return new ManageTimeSlots(store, substitutions, clock);
  }

  @Bean
  ManageAcademicTerms manageAcademicTerms(AcademicStore store, Clock clock) {
    return new ManageAcademicTerms(store, clock);
  }

  @Bean
  ManageCalendarEvents manageCalendarEvents(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    return new ManageCalendarEvents(store, substitutions, clock);
  }

  @Bean
  ManageTeachingSchedules manageTeachingSchedules(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    return new ManageTeachingSchedules(store, substitutions, clock);
  }

  @Bean
  ListTeacherScheduleOccurrences listTeacherScheduleOccurrences(
      AcademicStore store, SubstitutionReferences substitutions) {
    return new ListTeacherScheduleOccurrences(store, substitutions);
  }

  @Bean
  GetRecordDeactivationImpact getRecordDeactivationImpact(
      AcademicStore store, SubstitutionReferences substitutions) {
    return new GetRecordDeactivationImpact(store, substitutions);
  }
}
