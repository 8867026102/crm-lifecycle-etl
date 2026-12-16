package com.furnishka.crm.controller;
import com.furnishka.crm.service.EtlService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.*;
@RestController
@RequestMapping("/api")
public class EtlController {
 private final EtlService etl;
 public EtlController(EtlService etl){this.etl=etl;}
 @GetMapping("/health") public Map<String,Object> health(){return Map.of("status","UP","service","crm-lifecycle-etl","port",8086);}
 @PostMapping("/etl/run") public ResponseEntity<?> run() throws IOException {return ResponseEntity.ok(etl.runPipeline());}
 @GetMapping("/analytics/stages") public List<Map<String,Object>> stages(){return etl.leadCounts();}
 @GetMapping("/analytics/workload") public List<Map<String,Object>> workload(){return etl.workload();}
 @GetMapping("/analytics/renewal-value") public List<Map<String,Object>> renewal(){return etl.renewalValue();}
 @GetMapping("/analytics/source-performance") public List<Map<String,Object>> source(){return etl.sourceSqlShare();}
 @GetMapping("/analytics/high-severity-customers") public List<Map<String,Object>> tickets(){return etl.highSeverity();}
 @GetMapping("/analytics/warehouse-counts") public List<Map<String,Object>> counts(){return etl.counts();}
}
