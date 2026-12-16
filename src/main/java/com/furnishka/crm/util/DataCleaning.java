package com.furnishka.crm.util;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
public final class DataCleaning {
 private static final List<DateTimeFormatter> DATES = List.of(
  DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ofPattern("d/M/uuuu"),
  DateTimeFormatter.ofPattern("d-MMM-uuuu", Locale.ENGLISH),
  DateTimeFormatter.ofPattern("M/d/uuuu"));
 private static final Pattern EMAIL = Pattern.compile("^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$", Pattern.CASE_INSENSITIVE);
 private DataCleaning() {}
 public static String clean(String s) { return s == null ? "" : s.trim(); }
 public static String email(String s) {
  String v=clean(s).toLowerCase(Locale.ROOT);
  return EMAIL.matcher(v).matches()?v:"";
 }
 public static String phone(String s) {
  String v=clean(s); if(v.isEmpty()) return "";
  String digits=v.replaceAll("\\D","");
  if(digits.length()<7 || digits.length()>15) return "";
  return (v.startsWith("+")?"+":"")+digits;
 }
 public static LocalDate date(String s) {
  String v=clean(s); if(v.isEmpty()) return null;
  for(DateTimeFormatter f:DATES) try { return LocalDate.parse(v,f); } catch(DateTimeParseException ignored) {}
  return null;
 }
 public static BigDecimal amount(String s) {
  String v=clean(s).replace("$","").replace(",","").replace("₹","");
  if(v.isEmpty()) return null;
  try { BigDecimal n=new BigDecimal(v); return n.signum()<0?null:n; } catch(NumberFormatException e){return null;}
 }
 public static Integer integer(String s) {
  try { int n=Integer.parseInt(clean(s)); return n<0?null:n; } catch(Exception e){return null;}
 }
 public static String country(String s) {
  String v=clean(s).toLowerCase(Locale.ROOT);
  return switch(v) { case "in","india" -> "India"; case "us","usa","united states" -> "United States";
   case "uk","united kingdom" -> "United Kingdom"; case "uae","united arab emirates" -> "UAE";
   case "germany","de" -> "Germany"; default -> v.isBlank()?"Unknown":title(v); };
 }
 private static String title(String s) { String[] p=s.split("\\s+"); StringBuilder b=new StringBuilder();
  for(String x:p){if(b.length()>0)b.append(' '); b.append(x.substring(0,1).toUpperCase(Locale.ROOT)).append(x.substring(1));} return b.toString(); }
}
