package com.arturferreto.subdoc.substitution.adapter.config;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.arturferreto.subdoc.substitution.application.AnswerSubstitution;
import com.arturferreto.subdoc.substitution.application.BroadcastSubstituteNeeded;
import com.arturferreto.subdoc.substitution.application.CancelSubstitution;
import com.arturferreto.subdoc.substitution.application.CascadeDeactivation;
import com.arturferreto.subdoc.substitution.application.CreateLeave;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution;
import com.arturferreto.subdoc.substitution.application.ExportSubstitutions;
import com.arturferreto.subdoc.substitution.application.GetSubstitution;
import com.arturferreto.subdoc.substitution.application.LeaveCommands;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates;
import com.arturferreto.subdoc.substitution.application.ReadDashboard;
import com.arturferreto.subdoc.substitution.application.ReopenSubstitution;
import com.arturferreto.subdoc.substitution.application.ReviewSubstitutions;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions;
import com.arturferreto.subdoc.substitution.application.SendDailyReminders;
import com.arturferreto.subdoc.substitution.application.SendStartingSoonReminders;
import com.arturferreto.subdoc.substitution.application.SubstitutionTick;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class SubstitutionConfig {

  @Bean
  CreateSubstitution createSubstitution(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new CreateSubstitution(store, academic, clock);
  }

  @Bean
  CreateLeave createLeave(
      SubstitutionStore store,
      AcademicStore academic,
      Clock clock,
      CreateSubstitution createSubstitution) {
    return new CreateLeave(store, academic, clock, createSubstitution);
  }

  @Bean
  ValidateSubstitutionDraft validateSubstitutionDraft(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new ValidateSubstitutionDraft(store, academic, clock);
  }

  @Bean
  ListSubstituteCandidates listSubstituteCandidates(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new ListSubstituteCandidates(store, academic, clock);
  }

  @Bean
  SendStartingSoonReminders sendStartingSoonReminders(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new SendStartingSoonReminders(store, academic, clock);
  }

  @Bean
  BroadcastSubstituteNeeded broadcastSubstituteNeeded(
      SubstitutionStore store, AcademicStore academic, DeviceStore devices, Clock clock) {
    return new BroadcastSubstituteNeeded(store, academic, devices, clock);
  }

  @Bean
  GetSubstitution getSubstitution(SubstitutionStore store) {
    return new GetSubstitution(store);
  }

  @Bean
  SearchSubstitutions searchSubstitutions(SubstitutionStore store, Clock clock) {
    return new SearchSubstitutions(store, clock);
  }

  @Bean
  ReadDashboard readDashboard(
      SubstitutionStore store,
      AcademicStore academic,
      SearchSubstitutions searchSubstitutions,
      Clock clock) {
    return new ReadDashboard(store, academic, searchSubstitutions, clock);
  }

  @Bean
  ExportSubstitutions exportSubstitutions(
      SubstitutionStore store, SearchSubstitutions searchSubstitutions) {
    return new ExportSubstitutions(store, searchSubstitutions);
  }

  @Bean
  ReviewSubstitutions reviewSubstitutions(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new ReviewSubstitutions(store, academic, clock);
  }

  @Bean
  CascadeDeactivation cascadeDeactivation(SubstitutionStore store, Clock clock) {
    return new CascadeDeactivation(store, clock);
  }

  @Bean
  SubstitutionTick substitutionTick(
      SubstitutionStore store,
      ReviewSubstitutions review,
      CascadeDeactivation cascade,
      Clock clock) {
    return new SubstitutionTick(store, review, cascade, clock);
  }

  @Bean
  SendDailyReminders sendDailyReminders(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new SendDailyReminders(store, academic, clock);
  }

  @Bean
  UpdateSubstitution updateSubstitution(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new UpdateSubstitution(store, academic, clock);
  }

  @Bean
  CancelSubstitution cancelSubstitution(SubstitutionStore store, Clock clock) {
    return new CancelSubstitution(store, clock);
  }

  @Bean
  AnswerSubstitution answerSubstitution(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new AnswerSubstitution(store, academic, clock);
  }

  @Bean
  LeaveCommands leaveCommands(
      SubstitutionStore store,
      Clock clock,
      AnswerSubstitution answers,
      CancelSubstitution cancels,
      UpdateSubstitution updates) {
    return new LeaveCommands(store, clock, answers, cancels, updates);
  }

  @Bean
  ReopenSubstitution reopenSubstitution(
      SubstitutionStore store, AcademicStore academic, Clock clock) {
    return new ReopenSubstitution(store, academic, clock);
  }
}
