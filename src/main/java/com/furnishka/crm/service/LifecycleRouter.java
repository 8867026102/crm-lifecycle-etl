package com.furnishka.crm.service;

import com.furnishka.crm.model.LeadRoute;
import org.springframework.stereotype.Component;

@Component
public class LifecycleRouter {
 public LeadRoute classify(String id, String email, String company, int score, int companySize,
                           String crmStatus, boolean highSeverityOpenTicket, boolean hasOrder,
                           long daysUntilRenewal, boolean recentLead, boolean hasOpenOpportunity,
                           long leadAgeDays) {
  String stage, team, priority, reason;
  String status=crmStatus==null?"":crmStatus.trim().toLowerCase();
  if(highSeverityOpenTicket){stage="At-Risk Customer";team="Service";priority="P1";reason="High-severity open support ticket requires service attention";}
  else if(hasOrder&&daysUntilRenewal<=90&&daysUntilRenewal>=0){stage="Renewal Due";team="Renewals";priority=daysUntilRenewal<=30?"P1":"P2";reason="Existing customer contract ends within "+daysUntilRenewal+" days";}
  else if(hasOrder&&recentLead){stage="New Customer";team="Customer Success (Onboarding)";priority="P2";reason="Customer has a recent lead record and at least one valid order";}
  else if(hasOrder){stage="Active Customer";team="Account Management";priority="P3";reason="At least one valid order exists; manage adoption and account growth";}
  else if(status.equals("lost")){stage="Lost";team="Win-back";priority="P3";reason="CRM status is Lost; eligible for a later win-back campaign";}
  else if(status.equals("disqualified")){stage="Disqualified";team="Reactivation";priority="P3";reason="CRM status is Disqualified; retain for future requalification only";}
  else if(hasOpenOpportunity){stage="Opportunity";team=companySize>=1000?"Enterprise Sales":"Inside Sales";priority=score>=60?"P1":"P2";reason="Open opportunity exists in the CRM";}
  else if(score>=60||status.equals("qualified")){stage="SQL";team=companySize>=1000?"Enterprise Sales":"Inside Sales";priority="P1";reason="Lead score is "+score+" or CRM status is Qualified";}
  else if(score>=30){stage="MQL";team="Inside Sales";priority="P2";reason="Engagement score of "+score+" meets MQL threshold";}
  else if(leadAgeDays>90){stage="Dormant";team="Reactivation";priority="P3";reason="No customer or active opportunity and lead record is older than 90 days";}
  else{stage="Subscriber";team="Marketing Nurture";priority="P3";reason="No active opportunity or customer signal; continue nurture";}
  return new LeadRoute(id,email,company,score,stage,team,priority,reason);
 }
}
