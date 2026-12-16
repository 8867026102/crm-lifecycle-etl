-- All queries use the reproducible assignment date 2026-11-16.
-- Q1. Lead count by lifecycle stage
SELECT lifecycle_stage, COUNT(*) AS lead_count
FROM leads GROUP BY lifecycle_stage ORDER BY lifecycle_stage;

-- Q2. Workload by owning team and priority
SELECT assigned_team, priority, COUNT(*) AS lead_count
FROM leads GROUP BY assigned_team, priority ORDER BY assigned_team, priority;

-- Q3. Customer contract value in the next 90-day renewal window
SELECT COALESCE(SUM(amount), 0) AS renewal_window_value
FROM orders
WHERE contract_end_date BETWEEN DATE '2026-11-16' AND DATE '2027-02-14';

-- Q4. Share of SQL-or-better leads by acquisition source
SELECT source, COUNT(*) AS total_leads,
       SUM(CASE WHEN lifecycle_stage IN
         ('SQL','Opportunity','At-Risk Customer','Renewal Due','New Customer','Active Customer')
         THEN 1 ELSE 0 END) AS sql_or_better,
       ROUND(100.0 * SUM(CASE WHEN lifecycle_stage IN
         ('SQL','Opportunity','At-Risk Customer','Renewal Due','New Customer','Active Customer')
         THEN 1 ELSE 0 END) / COUNT(*), 2) AS share_pct
FROM leads GROUP BY source ORDER BY share_pct DESC;

-- Q5. Customers with a high-severity open/pending/escalated ticket, ranked by order value
SELECT l.lead_id, l.company, l.email, COALESCE((SELECT SUM(o.amount) FROM orders o WHERE o.lead_id=l.lead_id),0) AS customer_value,
       COUNT(DISTINCT t.ticket_id) AS high_open_tickets
FROM leads l JOIN tickets t ON t.lead_id=l.lead_id
WHERE t.severity='High' AND t.status<>'Closed'
GROUP BY l.lead_id,l.company,l.email ORDER BY customer_value DESC;
