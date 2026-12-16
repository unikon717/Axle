package dev.unikon.axle.config;

import java.io.*;
import java.util.*;
import java.nio.file.*;
import net.fabricmc.loader.api.FabricLoader;

/** Bounded Fabric settings with the same defaults and ranges as the shared specs. */
public final class Config {
    private final Path file;
    private final Map<String,Option<?>> entries;
    private Config(String name,Map<String,Option<?>> values){
        file=FabricLoader.getInstance().getConfigDir().resolve(name+".properties");
        entries=values;
        if(!Files.isRegularFile(file))return;
        var props=new Properties();
        try(var in=Files.newBufferedReader(file)){
            props.load(in);
            entries.forEach((key,value)->value.read(props.getProperty(key)));
        }catch(IOException|IllegalArgumentException e){
            org.slf4j.LoggerFactory.getLogger("Axle").warn("Cannot read "+file,e);
        }
    }
    public boolean isLoaded(){return true;}
    public void save(){
        var p=new Properties();
        entries.forEach((k,v)->p.setProperty(k,v.get().toString()));
        try(var out=Files.newBufferedWriter(file)){p.store(out,"Axle");}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    public abstract static class Option<T>{
        private final T fallback;
        private volatile T value;
        Option(T initial){fallback=value=initial;}
        public T get(){return value;}
        public T getDefault(){return fallback;}
        public void set(T updated){value=Objects.requireNonNull(updated);}
        abstract void read(String text);
    }
    public static final class BooleanValue extends Option<Boolean>{
        BooleanValue(boolean value){super(value);}
        void read(String s){if("true".equalsIgnoreCase(s)||"false".equalsIgnoreCase(s))set(Boolean.valueOf(s));}
    }
    public static final class IntValue extends Option<Integer>{
        final int min,max;
        IntValue(int v,int min,int max){super(v);this.min=min;this.max=max;}
        void read(String s){try{set(Math.clamp(Integer.parseInt(s),min,max));}catch(NumberFormatException ignored){}}
    }
    public static final class DoubleValue extends Option<Double>{
        final double min,max;
        DoubleValue(double v,double min,double max){super(v);this.min=min;this.max=max;}
        void read(String s){if(s!=null)try{double v=Double.parseDouble(s);if(Double.isFinite(v))set(Math.clamp(v,min,max));}catch(NumberFormatException ignored){}}
    }
    public static final class Builder{
        final Map<String,Option<?>> entries=new LinkedHashMap<>();
        String section="";
        public Builder comment(String text){return this;}
        public Builder push(String name){section=name+".";return this;}
        public Builder pop(){section="";return this;}
        private <T extends Option<?>> T add(String key,T opt){entries.put(section+key,opt);return opt;}
        public BooleanValue define(String key,boolean v){return add(key,new BooleanValue(v));}
        public DoubleValue defineInRange(String key,double v,double min,double max){return add(key,new DoubleValue(v,min,max));}
        public IntValue defineInRange(String key,int v,int min,int max){return add(key,new IntValue(v,min,max));}
        public Config build(String name){return new Config(name,entries);}
    }
}
