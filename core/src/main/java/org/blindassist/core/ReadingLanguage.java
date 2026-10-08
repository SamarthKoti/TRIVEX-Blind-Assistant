package org.blindassist.core;
public final class ReadingLanguage {
 private ReadingLanguage(){}
 public static String models(String code){if("hi".equals(code))return "hin+eng";if("kn".equals(code))return "kan+eng";if("mr".equals(code))return "mar+eng";if("te".equals(code))return "tel+eng";return "eng";}
}
