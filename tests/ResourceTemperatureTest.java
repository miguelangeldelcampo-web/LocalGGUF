package ar.com.migue.localgguf;
public class ResourceTemperatureTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        check(ResourceMeter.temperature(365).equals("36.5°C"),"tenths converted");
        check(ResourceMeter.temperature(-30).equals("-3.0°C"),"negative");
        check(ResourceMeter.temperature(Integer.MIN_VALUE).equals("—°C"),"unavailable");
        check(ResourceMeter.temperature(1200).equals("—°C"),"invalid");
        System.out.println("PASS: temperature conversion and unavailable sensor.");
    }
}
