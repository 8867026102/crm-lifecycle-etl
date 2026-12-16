package com.furnishka.crm.service;

import com.furnishka.crm.model.LeadRoute;
import com.furnishka.crm.util.DataCleaning;
import org.apache.commons.csv.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.Date;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class EtlService {
 private static final Logger log = LoggerFactory.getLogger(EtlService.class);
 private final JdbcTemplate jdbc;
 private final LifecycleRouter router;
 @Value("${etl.data-dir:./data/raw}") private String dataDir;
 @Value("${etl.output-dir:./output}") private String outputDir;
 @Value("${etl.as-of-date:2026-11-16}") private String asOf;
 private LocalDate today(){ return LocalDate.parse(asOf); }
 private record Row(String file, Map<String,String> values) {
  String get(String key){return DataCleaning.clean(values.get(key));}
  String id(){return get(switch(file){case "leads.csv"->"lead_id";case "activities.csv"->"activity_id";case "opportunities.csv"->"opp_id";case "orders.csv"->"order_id";default->"ticket_id";});}
  String lead(){return get("lead_id");}
 }
 private final Map<String,String> canonicalLead = new HashMap<>();
 private final Map<String,Integer> scores = new HashMap<>();
 public EtlService(JdbcTemplate jdbc, LifecycleRouter router){this.jdbc=jdbc;this.router=router;}

 @Transactional(rollbackFor = Exception.class)
 public synchronized Map<String,Object> runPipeline() throws IOException {
  Instant started=Instant.now();
  List<Row> leadRows=read("leads.csv"), activityRows=read("activities.csv"), oppRows=read("opportunities.csv"),
   orderRows=read("orders.csv"), ticketRows=read("tickets.csv");
  int sourceCount=leadRows.size()+activityRows.size()+oppRows.size()+orderRows.size()+ticketRows.size();
  log.info("ETL extract counts: leads={}, activities={}, opportunities={}, orders={}, tickets={}, total={}",leadRows.size(),activityRows.size(),oppRows.size(),orderRows.size(),ticketRows.size(),sourceCount);
  jdbc.update("DELETE FROM activities"); jdbc.update("DELETE FROM opportunities"); jdbc.update("DELETE FROM orders");
  jdbc.update("DELETE FROM tickets"); jdbc.update("DELETE FROM leads"); jdbc.update("DELETE FROM quarantine");
  canonicalLead.clear(); scores.clear();
  List<Map<String,String>> rejected=new ArrayList<>();
  Map<String,Row> cleanLeads=new LinkedHashMap<>();
  Map<String,String> emailToId=new HashMap<>();
  Set<String> leadIds=new HashSet<>();
  for(Row r:leadRows){
   String id=r.get("lead_id"), email=DataCleaning.email(r.get("email"));
   String reason="";
   if(id.isBlank()) reason="Missing lead_id";
   else if(email.isBlank()) reason="Missing or invalid email";
   else if(DataCleaning.date(r.get("created_date"))==null) reason="Missing or invalid created_date";
   else if(leadIds.contains(id)) reason="Duplicate lead_id";
   if(!reason.isBlank()){reject(rejected,r,reason);continue;}
   leadIds.add(id);
   String existing=emailToId.get(email);
   if(existing!=null){
    // Keep the earliest-created source row as canonical; attach duplicate source IDs to it.
    Row prior=cleanLeads.get(existing);
    LocalDate oldDate=DataCleaning.date(prior.get("created_date")), newDate=DataCleaning.date(r.get("created_date"));
    if(newDate.isBefore(oldDate)){
     reject(rejected,prior,"Duplicate email merged into earlier-created canonical lead "+id);
     cleanLeads.remove(existing); cleanLeads.put(id,r); emailToId.put(email,id); canonicalLead.put(existing,id); canonicalLead.put(id,id);
    } else {
     reject(rejected,r,"Duplicate email merged into canonical lead "+existing);
     canonicalLead.put(id,existing);
    }
   } else {cleanLeads.put(id,r); emailToId.put(email,id); canonicalLead.put(id,id);}
  }
  log.info("ETL lead validation: source={}, clean_unique={}, quarantined_so_far={}",leadRows.size(),cleanLeads.size(),rejected.size());
  // Resolve chains in duplicate mapping.
  for(String k:new ArrayList<>(canonicalLead.keySet())) canonicalLead.put(k,resolve(k));
  Set<String> activityIds=new HashSet<>();
  for(Row r:activityRows){
   String id=r.get("activity_id"), lead=resolve(r.lead()), type=r.get("activity_type").toLowerCase(Locale.ROOT);
   LocalDate d=DataCleaning.date(r.get("activity_date"));
   if(id.isBlank()||!activityIds.add(id)){reject(rejected,r,"Missing or duplicate activity_id");continue;}
   if(!cleanLeads.containsKey(lead)){reject(rejected,r,"Activity references unknown or unusable lead");continue;}
   if(d==null||d.isAfter(today())){reject(rejected,r,"Invalid or future activity_date");continue;}
   if(!Set.of("web_visit","email_open","form_submit","call","meeting","demo_request").contains(type)){reject(rejected,r,"Unknown activity_type");continue;}
   jdbc.update("INSERT INTO activities VALUES (?,?,?,?)",id,lead,type,Date.valueOf(d));
   int w=switch(type){case "web_visit"->1;case "email_open"->2;case "form_submit"->8;case "call"->6;case "meeting"->10;case "demo_request"->15;default->0;};
   scores.merge(lead,w,Integer::sum);
  }
  log.info("ETL activities: source={}, loaded={}, rejected_total={}",activityRows.size(),jdbc.queryForObject("SELECT COUNT(*) FROM activities",Integer.class),rejected.size());
  // Lead status and company profile contribute a modest, capped score.
  for(var e:cleanLeads.entrySet()){
   Row r=e.getValue(); int s=scores.getOrDefault(e.getKey(),0);
   if(r.get("lead_status").equalsIgnoreCase("qualified"))s+=20;
   Integer companySize=DataCleaning.integer(r.get("company_size"));
   if(companySize!=null && companySize>=1000)s+=10;
   scores.put(e.getKey(),Math.min(100,s));
  }
  Map<String,List<String>> openStages=new HashMap<>();
  Set<String> oppIds=new HashSet<>();
  for(Row r:oppRows){
   String id=r.get("opp_id"), lead=resolve(r.lead()), stage=normalizeStage(r.get("stage"));
   BigDecimal amount=DataCleaning.amount(r.get("amount")); LocalDate d=DataCleaning.date(r.get("close_date"));
   if(id.isBlank()||!oppIds.add(id)){reject(rejected,r,"Missing or duplicate opp_id");continue;}
   if(!cleanLeads.containsKey(lead)){reject(rejected,r,"Opportunity references unknown or unusable lead");continue;}
   if(stage.isBlank()||amount==null){reject(rejected,r,"Invalid opportunity stage or amount");continue;}
   jdbc.update("INSERT INTO opportunities VALUES (?,?,?,?,?)",id,lead,stage,amount,d==null?null:Date.valueOf(d));
   if(Set.of("Qualification","Proposal","Negotiation").contains(stage))openStages.computeIfAbsent(lead,k->new ArrayList<>()).add(stage);
  }
  log.info("ETL opportunities: source={}, loaded={}, rejected_total={}",oppRows.size(),jdbc.queryForObject("SELECT COUNT(*) FROM opportunities",Integer.class),rejected.size());
  Map<String,BigDecimal> customerValue=new HashMap<>();
  Map<String,LocalDate> renewalDate=new HashMap<>();
  Set<String> orderIds=new HashSet<>();
  for(Row r:orderRows){
   String id=r.get("order_id"), lead=resolve(r.lead()); BigDecimal amount=DataCleaning.amount(r.get("amount"));
   LocalDate orderDate=DataCleaning.date(r.get("order_date")), end=DataCleaning.date(r.get("contract_end_date"));
   if(id.isBlank()||!orderIds.add(id)){reject(rejected,r,"Missing or duplicate order_id");continue;}
   if(!cleanLeads.containsKey(lead)){reject(rejected,r,"Order references unknown or unusable lead");continue;}
   if(amount==null||orderDate==null||end==null){reject(rejected,r,"Invalid order amount or date");continue;}
   jdbc.update("INSERT INTO orders VALUES (?,?,?,?,?)",id,lead,Date.valueOf(orderDate),amount,Date.valueOf(end));
   customerValue.merge(lead,amount,BigDecimal::add);
   renewalDate.merge(lead,end,(a,b)->a.isBefore(b)?a:b);
  }
  log.info("ETL orders: source={}, loaded={}, rejected_total={}",orderRows.size(),jdbc.queryForObject("SELECT COUNT(*) FROM orders",Integer.class),rejected.size());
  Map<String,Boolean> highOpenTicket=new HashMap<>();
  Set<String> ticketIds=new HashSet<>();
  for(Row r:ticketRows){
   String id=r.get("ticket_id"), lead=resolve(r.lead()), status=title(r.get("status")), severity=title(r.get("severity"));
   LocalDate d=DataCleaning.date(r.get("opened_date"));
   if(id.isBlank()||!ticketIds.add(id)){reject(rejected,r,"Missing or duplicate ticket_id");continue;}
   if(!cleanLeads.containsKey(lead)){reject(rejected,r,"Ticket references unknown or unusable lead");continue;}
   if(d==null||!Set.of("Open","Pending","Escalated","Closed").contains(status)||!Set.of("Low","Medium","High").contains(severity)){
    reject(rejected,r,"Invalid ticket date, status or severity");continue;}
   jdbc.update("INSERT INTO tickets VALUES (?,?,?,?,?)",id,lead,Date.valueOf(d),status,severity);
   if(!status.equals("Closed")&&severity.equals("High"))highOpenTicket.put(lead,true);
  }
  log.info("ETL tickets: source={}, loaded={}, rejected_total={}",ticketRows.size(),jdbc.queryForObject("SELECT COUNT(*) FROM tickets",Integer.class),rejected.size());
  List<LeadRoute> routes=new ArrayList<>();
  for(var e:cleanLeads.entrySet()){
   String id=e.getKey(); Row r=e.getValue(); int score=scores.getOrDefault(id,0);
   LocalDate created=DataCleaning.date(r.get("created_date"));
   int size=DataCleaning.integer(r.get("company_size"))==null?0:DataCleaning.integer(r.get("company_size"));
   long age=Duration.between(created.atStartOfDay(),today().plusDays(1).atStartOfDay()).toDays();
   long renewal=renewalDate.containsKey(id)?ChronoUnit.DAYS.between(today(),renewalDate.get(id)):9999;
   LeadRoute route=router.classify(id,DataCleaning.email(r.get("email")),r.get("company"),score,size,
    r.get("lead_status"),highOpenTicket.getOrDefault(id,false),customerValue.containsKey(id),renewal,
    age<=30,openStages.containsKey(id),age);
   routes.add(route);
   jdbc.update("INSERT INTO leads VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
    id,r.get("first_name"),r.get("last_name"),route.email(),DataCleaning.phone(r.get("phone")),r.get("company"),
    DataCleaning.integer(r.get("company_size")),r.get("industry"),DataCleaning.country(r.get("country")),r.get("source"),
    title(r.get("lead_status")),Date.valueOf(created),r.get("owner"),score,route.stage(),route.team(),route.priority(),route.reason());
  }
  log.info("ETL routing: clean_leads_routed={}, rejected_records={}",routes.size(),rejected.size());
  for(Map<String,String> rej:rejected) jdbc.update("INSERT INTO quarantine(source_file,source_record_id,lead_id,reason,raw_record) VALUES (?,?,?,?,?)",
   rej.get("source_file"),rej.get("source_record_id"),rej.get("lead_id"),rej.get("reason"),rej.get("raw_record"));
  writeOutputs(routes,rejected);
  jdbc.update("INSERT INTO pipeline_run(started_at,completed_at,source_rows,clean_leads,rejected_rows,activities_loaded,opportunities_loaded,orders_loaded,tickets_loaded) VALUES (?,?,?,?,?,?,?,?,?)",
   java.sql.Timestamp.from(started),java.sql.Timestamp.from(Instant.now()),sourceCount,routes.size(),rejected.size(),
   jdbc.queryForObject("SELECT COUNT(*) FROM activities",Integer.class),jdbc.queryForObject("SELECT COUNT(*) FROM opportunities",Integer.class),
   jdbc.queryForObject("SELECT COUNT(*) FROM orders",Integer.class),jdbc.queryForObject("SELECT COUNT(*) FROM tickets",Integer.class));
  Map<String,Object> result=new LinkedHashMap<>();
  result.put("status","SUCCESS");result.put("asOfDate",today().toString());result.put("sourceRows",sourceCount);
  result.put("cleanLeads",routes.size());result.put("quarantinedRows",rejected.size());
  result.put("activitiesLoaded",jdbc.queryForObject("SELECT COUNT(*) FROM activities",Integer.class));
  result.put("opportunitiesLoaded",jdbc.queryForObject("SELECT COUNT(*) FROM opportunities",Integer.class));
  result.put("ordersLoaded",jdbc.queryForObject("SELECT COUNT(*) FROM orders",Integer.class));
  result.put("ticketsLoaded",jdbc.queryForObject("SELECT COUNT(*) FROM tickets",Integer.class));
  result.put("queueFiles",routes.stream().map(LeadRoute::team).distinct().count());
  return result;
 }
 private List<Row> read(String file)throws IOException{
  Path p=Paths.get(dataDir,file); if(!Files.exists(p))throw new FileNotFoundException("Missing input file: "+p);
  try(Reader reader=Files.newBufferedReader(p); CSVParser parser=CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setTrim(false).build().parse(reader)){
   List<Row> out=new ArrayList<>(); for(CSVRecord rec:parser){Map<String,String> m=new LinkedHashMap<>();for(String h:parser.getHeaderMap().keySet())m.put(h,rec.isMapped(h)?rec.get(h):"");out.add(new Row(file,m));}return out;
  }
 }
 private String resolve(String id){String x=id;Set<String> seen=new HashSet<>();while(canonicalLead.containsKey(x)&&!canonicalLead.get(x).equals(x)&&seen.add(x))x=canonicalLead.get(x);return x;}
 private void reject(List<Map<String,String>> out,Row r,String reason){Map<String,String> m=new LinkedHashMap<>();m.put("source_file",r.file());m.put("source_record_id",r.id());m.put("lead_id",r.lead());m.put("reason",reason);m.put("raw_record",r.values().toString());out.add(m);}
 private String normalizeStage(String s){String v=title(s);return Set.of("Qualification","Proposal","Negotiation","Closed Won","Closed Lost").contains(v)?v:"";}
 private String title(String s){String v=DataCleaning.clean(s).toLowerCase(Locale.ROOT);if(v.isBlank())return "";String[] p=v.split("[ _-]+");StringJoiner j=new StringJoiner(" ");for(String q:p)j.add(q.substring(0,1).toUpperCase(Locale.ROOT)+q.substring(1));return j.toString();}
 private void writeOutputs(List<LeadRoute> routes,List<Map<String,String>> rejected)throws IOException{
  Path dir=Paths.get(outputDir);Files.createDirectories(dir);
  Set<String> teams=new TreeSet<>(List.of("Inside Sales","Enterprise Sales","Customer Success (Onboarding)","Service","Renewals","Win-back","Account Management","Marketing Nurture","Reactivation"));
  for(String team:teams){String file=team.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","_").replaceAll("^_|_$","")+"_queue.csv";
   try(BufferedWriter w=Files.newBufferedWriter(dir.resolve(file));CSVPrinter p=new CSVPrinter(w,CSVFormat.DEFAULT.builder().setHeader("lead_id","email","company","score","lifecycle_stage","team","priority","reason").build())){
    for(LeadRoute r:routes)if(r.team().equals(team))p.printRecord(r.leadId(),r.email(),r.company(),r.score(),r.stage(),r.team(),r.priority(),r.reason());
   }}
  try(BufferedWriter w=Files.newBufferedWriter(dir.resolve("rejects.csv"));CSVPrinter p=new CSVPrinter(w,CSVFormat.DEFAULT.builder().setHeader("source_file","source_record_id","lead_id","reason","raw_record").build())){
   for(Map<String,String> r:rejected)p.printRecord(r.get("source_file"),r.get("source_record_id"),r.get("lead_id"),r.get("reason"),r.get("raw_record"));
  }
 }
 public List<Map<String,Object>> leadCounts(){return jdbc.queryForList("SELECT lifecycle_stage,COUNT(*) AS lead_count FROM leads GROUP BY lifecycle_stage ORDER BY lifecycle_stage");}
 public List<Map<String,Object>> workload(){return jdbc.queryForList("SELECT assigned_team,priority,COUNT(*) AS lead_count FROM leads GROUP BY assigned_team,priority ORDER BY assigned_team,priority");}
 public List<Map<String,Object>> renewalValue(){return jdbc.queryForList("SELECT COALESCE(SUM(o.amount),0) AS renewal_window_value FROM orders o WHERE o.contract_end_date BETWEEN DATE '"+today()+"' AND DATEADD('DAY',90,DATE '"+today()+"')");}
 public List<Map<String,Object>> sourceSqlShare(){return jdbc.queryForList("SELECT source,COUNT(*) AS total_leads,SUM(CASE WHEN lifecycle_stage IN ('SQL','Opportunity','At-Risk Customer','Renewal Due','New Customer','Active Customer') THEN 1 ELSE 0 END) AS sql_or_better, ROUND(100.0*SUM(CASE WHEN lifecycle_stage IN ('SQL','Opportunity','At-Risk Customer','Renewal Due','New Customer','Active Customer') THEN 1 ELSE 0 END)/COUNT(*),2) AS share_pct FROM leads GROUP BY source ORDER BY share_pct DESC");}
 public List<Map<String,Object>> highSeverity(){return jdbc.queryForList("SELECT l.lead_id,l.company,l.email,COALESCE((SELECT SUM(o.amount) FROM orders o WHERE o.lead_id=l.lead_id),0) AS customer_value,COUNT(DISTINCT t.ticket_id) AS high_open_tickets FROM leads l JOIN tickets t ON t.lead_id=l.lead_id WHERE t.severity='High' AND t.status<>'Closed' GROUP BY l.lead_id,l.company,l.email ORDER BY customer_value DESC");}
 public List<Map<String,Object>> counts(){return jdbc.queryForList("SELECT (SELECT COUNT(*) FROM leads) leads,(SELECT COUNT(*) FROM activities) activities,(SELECT COUNT(*) FROM opportunities) opportunities,(SELECT COUNT(*) FROM orders) orders,(SELECT COUNT(*) FROM tickets) tickets,(SELECT COUNT(*) FROM quarantine) quarantined");}
}
