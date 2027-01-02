package ar.com.migue.localgguf;
public class GesturePolicyTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        check(GesturePolicy.left(-100,10,8),"left swipe");
        check(!GesturePolicy.left(100,10,8),"right swipe not properties");
        check(GesturePolicy.swipeDirection(100,10,8,true)==1,"right hides");
        check(GesturePolicy.swipeDirection(-100,10,8,true)==-1,"left opens info");
        check(GesturePolicy.swipeDirection(100,10,8,false)==0,"right reserved for scroll where needed");
        check(GesturePolicy.swipeDirection(32,40,8,true)==0,"vertical gesture never hides");
        check(GesturePolicy.swipeDirection(5,0,8,true)==0,"tap never hides");
        check(!GesturePolicy.left(-5,0,8),"small tap is not swipe");
        check(!GesturePolicy.left(-30,100,8),"vertical scroll");
        check(GesturePolicy.horizontal(100,20,8),"tear right");
        check(GesturePolicy.horizontal(-100,20,8),"tear left");
        check(GesturePolicy.vertical(12,45,8),"vertical ownership");
        check(GesturePolicy.vertical(35,32,8),"ambiguous diagonal yields to scroll");
        check(!GesturePolicy.vertical(100,10,8),"horizontal not vertical");
        check(!GesturePolicy.vertical(4,5,8),"tap not vertical");
        System.out.println("PASS: left/right tear direction, app properties swipe, tap/vertical arbitration, vertical ownership.");
    }
}
