package com.furnishka.crm.model;
public record LeadRoute(String leadId, String email, String company, int score, String stage, String team,
                        String priority, String reason) {}
