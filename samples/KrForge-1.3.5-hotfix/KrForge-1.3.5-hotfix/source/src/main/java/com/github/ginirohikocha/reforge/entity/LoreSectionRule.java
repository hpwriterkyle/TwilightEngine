package com.github.ginirohikocha.reforge.entity;
public final class LoreSectionRule {
 private String start, end;
 public LoreSectionRule(String a,String b){start=a;end=b;}
 public boolean isIncomplete(){return start==null||end==null||start.isEmpty()||end.isEmpty();}
 public String getStart(){return start;} public String getEnd(){return end;}
 public void setStart(String v){start=v;} public void setEnd(String v){end=v;}
}
