package com.furnishka.crm.service;
import com.furnishka.crm.model.LeadRoute;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LifecycleRouterTest {
 private final LifecycleRouter router=new LifecycleRouter();
 @Test void highSeverityTicketOverridesRenewalAndSales(){
  LeadRoute r=router.classify("L1","a@b.com","Acme",90,2000,"Qualified",true,true,10,false,true,200);
  assertEquals("At-Risk Customer",r.stage()); assertEquals("Service",r.team()); assertEquals("P1",r.priority());
 }
 @Test void renewalCustomerRoutesToRenewals(){
  LeadRoute r=router.classify("L2","a@b.com","Acme",20,100,"New",false,true,25,false,false,200);
  assertEquals("Renewal Due",r.stage()); assertEquals("Renewals",r.team()); assertEquals("P1",r.priority());
 }
 @Test void enterpriseOpportunityRoutesToEnterpriseSales(){
  LeadRoute r=router.classify("L3","a@b.com","Acme",45,1500,"Working",false,false,9999,false,true,20);
  assertEquals("Opportunity",r.stage()); assertEquals("Enterprise Sales",r.team());
 }
 @Test void lowEngagementRecentLeadIsNurtured(){
  LeadRoute r=router.classify("L4","a@b.com","Acme",5,20,"New",false,false,9999,false,false,10);
  assertEquals("Subscriber",r.stage()); assertEquals("Marketing Nurture",r.team());
 }
}
