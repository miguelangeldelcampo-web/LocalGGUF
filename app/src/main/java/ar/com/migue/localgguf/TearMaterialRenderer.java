package ar.com.migue.localgguf;

import android.content.Context;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Build;
import android.util.Log;

/** Renders the actual black cloth texture and frayed photo edges with GPU meshes.
 * The atlas is decoded once off the UI thread; there are no screenshots/bitmaps
 * of the launcher or per-frame image decodes. */
final class TearMaterialRenderer {
    private final TearMaterialGeometry model=new TearMaterialGeometry();
    private final Paint meshPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Paint fiberPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bandPath=new Path();
    private final float density;
    private ClothTextureCache.Atlas prepared;
    private BitmapShader weaveShader,topShader,bottomShader;
    private boolean meshDisabled,active,disposed;

    TearMaterialRenderer(int paletteColor,float density){
        this.density=density;fiberPaint.setStrokeCap(Paint.Cap.ROUND);
    }
    void prepare(Context context){
        disposed=false;
        ClothTextureCache.request(context,result->{if(!disposed)prepared=result;});
    }
    void resize(int w,int h){clearGesture();}
    void beginGesture(){
        clearGesture();active=true;
        // If loading finishes during motion, do not suddenly replace the material.
        if(prepared!=null){
            weaveShader=new BitmapShader(prepared.weave,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR);
            topShader=new BitmapShader(prepared.top,Shader.TileMode.MIRROR,Shader.TileMode.CLAMP);
            bottomShader=new BitmapShader(prepared.bottom,Shader.TileMode.MIRROR,Shader.TileMode.CLAMP);
        }
    }
    void clearGesture(){active=false;weaveShader=topShader=bottomShader=null;}
    void dispose(){disposed=true;prepared=null;clearGesture();}
    void build(TearGeometry geometry,float tension){
        float texel=1.65f/Math.max(.5f,density);
        model.build(geometry,density,tension,texel,texel,0xff161616);
    }
    void drawInside(Canvas canvas){
        drawSolid(canvas,model.top.shadow,model.top.shadow.lighting);
        drawSolid(canvas,model.bottom.shadow,model.bottom.shadow.lighting);
        drawSolid(canvas,model.top.section,model.top.section.lighting);
        drawSolid(canvas,model.bottom.section,model.bottom.section.lighting);
    }
    void drawOutside(Canvas canvas){
        textured(canvas,model.top.cloth,weaveShader);
        textured(canvas,model.bottom.cloth,weaveShader);
    }
    void drawRim(Canvas canvas){
        textured(canvas,model.top.rim,topShader);
        textured(canvas,model.bottom.rim,bottomShader);
        fibers(canvas,model.top,true);fibers(canvas,model.bottom,false);
    }
    private void textured(Canvas c,TearMaterialGeometry.Mesh mesh,BitmapShader shader){
        if(mesh.indices==0)return;
        if(active&&shader!=null&&supportsMesh(c)){
            try{
                meshPaint.setColor(Color.WHITE);meshPaint.setShader(shader);
                c.drawVertices(Canvas.VertexMode.TRIANGLES,mesh.vertices*2,mesh.xy,0,mesh.uv,0,
                        mesh.texture,0,mesh.triangles,0,mesh.indices,meshPaint);
                meshPaint.setShader(null);return;
            }catch(RuntimeException ex){
                meshPaint.setShader(null);meshDisabled=true;
                Log.w("LocalGGUF","Texturas GPU no soportadas; se usará tela procedural",ex);
            }
        }
        drawSolid(c,mesh,mesh.fallback);
    }
    private boolean supportsMesh(Canvas c){return !meshDisabled&&(!c.isHardwareAccelerated()||Build.VERSION.SDK_INT>=29);}
    private void drawSolid(Canvas c,TearMaterialGeometry.Mesh mesh,int[] colors){
        if(mesh.indices==0)return;
        meshPaint.setShader(null);meshPaint.setColor(Color.WHITE);
        if(supportsMesh(c)){
            try{
                c.drawVertices(Canvas.VertexMode.TRIANGLES,mesh.vertices*2,mesh.xy,0,null,0,
                        colors,0,mesh.triangles,0,mesh.indices,meshPaint);return;
            }catch(RuntimeException ex){meshDisabled=true;Log.w("LocalGGUF","Mallas no soportadas",ex);}
        }
        for(int r=0;r<mesh.rows-1;r++){
            bandPath.rewind();int a=r*2;bandPath.moveTo(mesh.xy[a],mesh.xy[a+1]);
            for(int i=1;i<mesh.columns;i++){int k=(i*mesh.rows+r)*2;bandPath.lineTo(mesh.xy[k],mesh.xy[k+1]);}
            for(int i=mesh.columns-1;i>=0;i--){int k=(i*mesh.rows+r+1)*2;bandPath.lineTo(mesh.xy[k],mesh.xy[k+1]);}
            bandPath.close();
            int mid=(mesh.columns/2)*mesh.rows+r;
            meshPaint.setColor(blend(colors[mid],colors[mid+1]));c.drawPath(bandPath,meshPaint);
        }
    }
    private void fibers(Canvas c,TearMaterialGeometry.Lip lip,boolean upper){
        if(lip.fiberCount<=0)return;
        float strength=lip.colorStrength;
        fiberPaint.setStrokeWidth(Math.max(.45f,density*.59f));
        fiberPaint.setColor(TearMaterialGeometry.scaleAlpha(0xc6090909,strength));
        c.drawLines(lip.fiberLines,0,lip.fiberCount,fiberPaint);
        fiberPaint.setStrokeWidth(Math.max(.35f,density*.29f));
        fiberPaint.setColor(TearMaterialGeometry.scaleAlpha(upper?0x9c6a6a6a:0x80525252,strength));
        c.drawLines(lip.fiberLines,0,lip.fiberCount,fiberPaint);
        if(lip.fineCount>0){
            fiberPaint.setColor(TearMaterialGeometry.scaleAlpha(0x926c6c6c,strength));
            c.drawLines(lip.fineLines,0,lip.fineCount,fiberPaint);
        }
    }
    private static int blend(int a,int b){return Color.argb((Color.alpha(a)+Color.alpha(b))/2,
            (Color.red(a)+Color.red(b))/2,(Color.green(a)+Color.green(b))/2,(Color.blue(a)+Color.blue(b))/2);}
}
