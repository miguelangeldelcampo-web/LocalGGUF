package ar.com.migue.localgguf;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Rect;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.Spinner;

/** Palette-aware rounded native menus; keeps Android list/dialog behavior and accessibility. */
final class RoundedMenus {
    static AlertDialog.Builder builder(Activity activity,UiPalette palette){
        int theme=UiPalette.dark(palette.card)?android.R.style.Theme_Material_Dialog_Alert:
                android.R.style.Theme_Material_Light_Dialog_Alert;
        return new AlertDialog.Builder(activity,theme){
            @Override public AlertDialog show(){
                AlertDialog dialog=create();
                RoundedMenus.show(dialog,palette);
                return dialog;
            }
        };
    }
    static void show(AlertDialog dialog,UiPalette palette){
        dialog.show();
        Window window=dialog.getWindow();
        if(window==null)return;
        float density=dialog.getContext().getResources().getDisplayMetrics().density;
        int nativeText=UiPalette.dark(palette.card)?UiPalette.WHITE:UiPalette.BLACK;
        int action=UiPalette.legible(palette.accent,palette.card);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(UiPalette.readableAlpha(palette.card,242,nativeText,palette.cardText,action));
        bg.setCornerRadius(24*density);
        window.setBackgroundDrawable(bg);
        View decor=window.getDecorView();
        decor.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        decor.setClipToOutline(true);
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            Button button=dialog.getButton(which);
            if(button!=null)button.setTextColor(action);
        }
    }
    static void dropdown(Spinner spinner,UiPalette palette){
        float density=spinner.getResources().getDisplayMetrics().density;
        final int padding=Math.round(10*density);
        GradientDrawable bg=new GradientDrawable(){
            @Override public boolean getPadding(Rect out){
                out.set(padding,padding,padding,padding);return true;
            }
        };
        bg.setCornerRadius(18*density);
        bg.setColor(palette.card);
        // Keep row content and selection highlights safely inside rounded corners.
        spinner.setPopupBackgroundDrawable(bg);
    }
    private RoundedMenus(){}
}
