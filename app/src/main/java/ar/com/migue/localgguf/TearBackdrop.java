package ar.com.migue.localgguf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.AtomicFile;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;

/** A bounded private image copy; never relies on a permanent external URI or storage permission. */
final class TearBackdrop {
    private static final int MAX_SIDE=1440;
    private static final AtomicInteger REVISION=new AtomicInteger();
    static int revision(){return REVISION.get();}
    static File file(Context c){return new File(c.getFilesDir(),"tear_backdrop.jpg");}
    static boolean customized(Context c){return file(c).isFile();}
    static Bitmap load(Context c){
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inPreferredConfig=Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(file(c).getAbsolutePath(),opts);
    }
    static void reset(Context c){new AtomicFile(file(c)).delete();REVISION.incrementAndGet();}
    static void importImage(Context c,Uri uri)throws IOException{
        BitmapFactory.Options info=new BitmapFactory.Options();info.inJustDecodeBounds=true;
        try(InputStream stream=c.getContentResolver().openInputStream(uri)){
            if(stream==null)throw new IOException("No se pudo leer la imagen");
            BitmapFactory.decodeStream(stream,null,info);
        }
        if(info.outWidth<=0||info.outHeight<=0)throw new IOException("Archivo de imagen inválido");
        int sample=1;
        while(Math.max(info.outWidth,info.outHeight)/sample>MAX_SIDE*2 && sample<(1<<29))sample*=2;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=sample;opts.inPreferredConfig=Bitmap.Config.RGB_565;
        Bitmap decoded=null, scaled=null;
        try{
            try(InputStream stream=c.getContentResolver().openInputStream(uri)){
                if(stream==null)throw new IOException("No se pudo leer la imagen");
                decoded=BitmapFactory.decodeStream(stream,null,opts);
            }
            if(decoded==null)throw new IOException("Imagen no compatible");
            float factor=Math.min(1f,MAX_SIDE/(float)Math.max(decoded.getWidth(),decoded.getHeight()));
            scaled=factor==1f?decoded:Bitmap.createScaledBitmap(decoded,
                    Math.max(1,Math.round(decoded.getWidth()*factor)),Math.max(1,Math.round(decoded.getHeight()*factor)),true);
            AtomicFile target=new AtomicFile(file(c));FileOutputStream out=null;
            try{
                out=target.startWrite();
                if(!scaled.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException("No se pudo guardar la imagen");
                target.finishWrite(out);REVISION.incrementAndGet();
            }catch(IOException|RuntimeException ex){if(out!=null)target.failWrite(out);throw ex;}
        }catch(OutOfMemoryError ex){throw new IOException("Imagen demasiado grande para la memoria disponible",ex);}
        finally{
            if(scaled!=null&&scaled!=decoded)scaled.recycle();
            if(decoded!=null)decoded.recycle();
        }
    }
    private TearBackdrop(){}
}
