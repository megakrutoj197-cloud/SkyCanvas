package ru.skycanvas.client;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Files;
import java.util.Base64;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Bounded image import, preserves existing alpha and optionally removes edge-connected background. */
public final class StickerImport {
    private StickerImport() {}
    public static String prepare(File file, boolean cutBackground) throws IOException {
        if (Files.size(file.toPath()) > 20L * 1024 * 1024) throw new IOException("Файл больше 20 МБ");
        BufferedImage source;
        try (ImageInputStream input = ImageIO.createImageInputStream(file)) {
            if (input == null) throw new IOException("Не удалось открыть файл");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Неизвестный формат");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 1 || h < 1 || w > 8192 || h > 8192 || (long) w*h > 24_000_000L) throw new IOException("Слишком большое изображение");
                var param = reader.getDefaultReadParam();
                int sample = Math.max(1, Math.max(w,h)/512);
                param.setSourceSubsampling(sample,sample,0,0);
                source = reader.read(0,param);
            } finally { reader.dispose(); }
        }
        BufferedImage image = resize(source, 192);
        if (cutBackground) removeEdgeBackground(image);
        for (int size : new int[]{192,160,128,112,96,80,64,48,32}) {
            BufferedImage scaled = resize(image,size);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ImageIO.write(scaled,"png",output)) throw new IOException("PNG недоступен");
            if (output.size() <= 12000) return Base64.getEncoder().encodeToString(output.toByteArray());
        }
        throw new IOException("Изображение не помещается в лимит");
    }
    static BufferedImage resize(BufferedImage source,int maxSide) {
        double ratio = Math.min(1.0,maxSide/(double)Math.max(source.getWidth(),source.getHeight()));
        int w=Math.max(1,(int)Math.round(source.getWidth()*ratio)), h=Math.max(1,(int)Math.round(source.getHeight()*ratio));
        BufferedImage result=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=result.createGraphics();
        try {g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);g.drawImage(source,0,0,w,h,null);} finally {g.dispose();}
        return result;
    }
    static void removeEdgeBackground(BufferedImage image) {
        int w=image.getWidth(), h=image.getHeight(), n=w*h;
        int[] pixels=image.getRGB(0,0,w,h,null,0,w);
        // Existing transparent stickers are already cut out.
        for(int p:pixels) if((p>>>24)<16) return;
        int[] corners={pixels[0],pixels[w-1],pixels[(h-1)*w],pixels[n-1]};
        boolean[] seen=new boolean[n]; int[] queue=new int[n]; int tail=0;
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
            if(x!=0 && x!=w-1 && y!=0 && y!=h-1) continue;
            int i=y*w+x;
            if(matches(pixels[i],corners)) {seen[i]=true;queue[tail++]=i;}
        }
        for(int head=0;head<tail;head++) {
            int i=queue[head], x=i%w,y=i/w;
            int[] neighbors={x>0?i-1:-1,x<w-1?i+1:-1,y>0?i-w:-1,y<h-1?i+w:-1};
            for(int j:neighbors) if(j>=0 && !seen[j] && matches(pixels[j],corners)) {seen[j]=true;queue[tail++]=j;}
        }
        // Don't silently erase an entire uniform image.
        if(tail>=n*0.98) return;
        for(int i=0;i<n;i++) if(seen[i]) pixels[i]=0;
        image.setRGB(0,0,w,h,pixels,0,w);
    }
    private static boolean matches(int pixel,int[] colors) {
        if((pixel>>>24)<16) return true;
        for(int p:colors) {
            int r=((pixel>>16)&255)-((p>>16)&255),g=((pixel>>8)&255)-((p>>8)&255),b=(pixel&255)-(p&255);
            if(r*r+g*g+b*b<=46*46) return true;
        }
        return false;
    }
}
