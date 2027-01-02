package ar.com.migue.localgguf;
public class ModelResidencyPolicyTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        long m=ModelResidencyPolicy.MINUTE_MS;
        check(ModelResidencyPolicy.parseMinutes("0",5)==1,"lower bound");
        check(ModelResidencyPolicy.parseMinutes("999",5)==120,"upper bound");
        check(ModelResidencyPolicy.parseMinutes("",5)==5,"blank preserves setting");
        check(ModelResidencyPolicy.nextDelay(10*m,-1,0,5)==Long.MAX_VALUE,"unloaded");
        check(ModelResidencyPolicy.nextDelay(5*m-1,0,-1,5)==1,"idle boundary");
        check(ModelResidencyPolicy.nextDelay(5*m,0,-1,5)==0,"idle expiry");
        check(ModelResidencyPolicy.nextDelay(9*m,8*m,0,5)==m,"charger sooner than idle");
        check(ModelResidencyPolicy.nextDelay(10*m,10*m,0,5)==0,"charger expires immediately");
        check(ModelResidencyPolicy.chargingSince(true,0,5*m)==0,"sticky update keeps original start");
        check(ModelResidencyPolicy.chargingSince(false,0,5*m)==-1,"disconnect");
        check(ModelResidencyPolicy.chargingSince(true,-1,9*m)==9*m,"reconnect resets");
        check(ModelResidencyPolicy.nextDelay(10*m,10*m,9*m,5)==5*m,"reconnect grants new period");
        check(ModelResidencyPolicy.nextDelay(99*m,0,-1,5)==0,"long sleep");
        check(ModelResidencyPolicy.nextDelay(3*m,0,-1,2)==0,"setting reduced");
        System.out.println("PASS: configurable idle, charging boundaries, reconnect, suspend and settings.");
    }
}
