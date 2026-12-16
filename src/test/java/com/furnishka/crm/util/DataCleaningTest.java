package com.furnishka.crm.util;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
class DataCleaningTest {
 @Test void normalizesEmail(){assertEquals("person@example.com",DataCleaning.email(" Person@Example.com "));}
 @Test void rejectsInvalidEmail(){assertEquals("",DataCleaning.email("not-an-email"));}
 @Test void parsesSupportedDates(){
  assertEquals(LocalDate.of(2026,11,16),DataCleaning.date("2026-11-16"));
  assertEquals(LocalDate.of(2026,11,16),DataCleaning.date("16/11/2026"));
  assertEquals(LocalDate.of(2026,11,16),DataCleaning.date("16-Nov-2026"));
 }
 @Test void normalizesPhone(){assertEquals("+918877665544",DataCleaning.phone("+91 88776-65544"));}
 @Test void rejectsShortPhone(){assertEquals("",DataCleaning.phone("1234"));}
 @Test void parsesCurrency(){assertEquals(new BigDecimal("24000"),DataCleaning.amount("$24,000"));}
 @Test void rejectsNegativeAmounts(){assertNull(DataCleaning.amount("-100"));}
}
