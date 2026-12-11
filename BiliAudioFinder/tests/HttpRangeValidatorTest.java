package com.example.biliaudio;
public class HttpRangeValidatorTest {
 static void check(HttpRangeValidator.Action expected,HttpRangeValidator.Decision d) {
  if(d.action!=expected)throw new AssertionError(expected+" != "+d.action+" : "+d.reason);
 }
 public static void main(String[] args) {
  check(HttpRangeValidator.Action.APPEND,HttpRangeValidator.decide(100,200,"\"v1\"",null,206,"bytes 100-199/200",100,"\"v1\"",null));
  check(HttpRangeValidator.Action.FAIL,HttpRangeValidator.decide(100,200,"\"v1\"",null,206,"bytes 99-199/200",101,"\"v1\"",null));
  check(HttpRangeValidator.Action.FAIL,HttpRangeValidator.decide(100,200,"\"v1\"",null,206,"bytes 100-199/200",100,"\"v2\"",null));
  check(HttpRangeValidator.Action.RESTART,HttpRangeValidator.decide(100,200,"\"v1\"",null,200,null,200,"\"v2\"",null));
  check(HttpRangeValidator.Action.COMPLETE,HttpRangeValidator.decide(200,200,"\"v1\"",null,416,"bytes */200",-1,"\"v1\"",null));
  check(HttpRangeValidator.Action.FAIL,HttpRangeValidator.decide(100,200,null,null,206,"bytes 100-199/200",100,null,null));
  check(HttpRangeValidator.Action.FAIL,HttpRangeValidator.decide(100,200,"\"v1\"",null,206,"bytes 100-199/200",90,"\"v1\"",null));
  System.out.println("PASS 7 HTTP Range / ETag scenarios");
 }
}
