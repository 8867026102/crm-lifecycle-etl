# Lifecycle design (Part A)

**As-of date:** 2026-11-16. All age and renewal calculations use this fixed date, not the machine clock.

| Stage | Entry condition | Owner team | Why / next action |
|---|---|---|---|
| At-Risk Customer | Has a valid order and a non-closed High-severity ticket | Service | Resolve urgent customer issue before commercial outreach |
| Renewal Due | Has a valid order with a contract end date from today through 90 days | Renewals | Start renewal conversation; P1 within 30 days, otherwise P2 |
| New Customer | Has a valid order and lead record is no more than 30 days old | Customer Success (Onboarding) | Guide activation and initial adoption |
| Active Customer | Has a valid order and does not meet the earlier customer conditions | Account Management | Adoption, retention and expansion |
| Lost | No valid order and CRM lead status is Lost | Win-back | Revisit after an appropriate cooling-off period |
| Disqualified | No valid order and CRM lead status is Disqualified | Reactivation | Retain for future requalification; do not treat as active sales |
| Opportunity | Has an open Qualification, Proposal or Negotiation opportunity | Enterprise Sales for company size >= 1,000; otherwise Inside Sales | Work the active commercial opportunity |
| SQL | Score >= 60 or CRM lead status is Qualified | Enterprise Sales for company size >= 1,000; otherwise Inside Sales | Sales-ready follow-up |
| MQL | Score >= 30 and no higher-priority condition | Inside Sales | Sales development review |
| Dormant | No order/opportunity and lead record is older than 90 days | Reactivation | Re-engagement campaign |
| Subscriber | Remaining clean leads | Marketing Nurture | Continue low-cost nurture until intent increases |

## Lead score

Activity points: `web_visit=1`, `email_open=2`, `form_submit=8`, `call=6`, `meeting=10`, `demo_request=15`. Add 20 for CRM status Qualified and 10 for company size >=1,000. Cap at 100. Future-dated and unknown activity types are quarantined and do not score. This gives explicit intent (demo, meeting, form) more weight than passive browsing. Thresholds: 60 SQL; 30 MQL.

## Precedence

Exactly one route is assigned using this precedence: high-severity open ticket > renewal window > new customer > active customer > Lost > Disqualified > open opportunity > SQL > MQL > Dormant > Subscriber. Customer support and renewal risk take precedence over sales activity to avoid inappropriate sales messaging. Customer status (any valid order) takes precedence over pre-customer lead statuses.

## Assumptions to confirm

1. **Renewal window is 90 days.** Confirm whether Furnishka wants 30/60/90 days and whether end date is inclusive.
2. **High severity means High and ticket is not Closed.** Confirm whether Pending and Escalated tickets should always suppress sales outreach (this implementation treats both as open).
3. **Enterprise threshold is 1,000 employees.** Confirm the actual company-size boundary and whether industry/contract value should also determine ownership.
4. **Duplicate identity is normalized email.** Keep the earliest-created valid lead as canonical and remap child records from duplicate lead IDs. Confirm whether CRM account/contact IDs should be the primary identity instead.
5. **SQL score threshold is 60; MQL is 30.** Confirm weights and whether status Qualified should override a lower score.
6. **New customer is a lead record created within 30 days of the order lifecycle reference date.** A true first-order date should ideally drive onboarding age; confirm expected definition.
