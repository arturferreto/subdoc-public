package com.arturferreto.subdoc.academic.adapter.firestore;

import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.UniqueKey;
import org.junit.jupiter.api.Test;

class UniqueKeyIdTest {

  @Test
  void theIdIsTheKindAndTheSha256OfTheNormalizedValue() {
    assertThat(FirestoreAcademicStore.uniqueKeyId(UniqueKey.subjectName("  Banco   de DADOS ")))
        .isEqualTo(
            "subject_name__ae783974fbab234e78a74c91f861fa8759bef39a20b1c270bfb7239e4b07f3f3");
    assertThat(
            FirestoreAcademicStore.uniqueKeyId(
                UniqueKey.className(new CourseId("AbC"), "1º Ano", 2026)))
        .isEqualTo("class_name__7ba15d418582d0b6a63a2d2722e7ab1f85d3ce749b8b8d3cf2a9810f9ffeb2b6");
  }
}
