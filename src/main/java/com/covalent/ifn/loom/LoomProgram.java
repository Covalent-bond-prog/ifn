package com.covalent.ifn.loom;

import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public record LoomProgram(Map<String,List<Op>> functions, List<Export> exports) {
    public enum Code { BIND, SEND, COLLECT, STAGE, FORWARD, WAIT, PRINT, RETURN, SEQUENCE_FACES, SEQUENCE_PHYSICAL, SEQUENCE_PUT, SEQUENCE_TAKE }
    public record Op(Code code, String variable, String selector, net.minecraft.core.Direction face, Item item, long count, int timeout, String result) {
        public Op(Code code,String variable,String selector,net.minecraft.core.Direction face,Item item,long count,int timeout) {
            this(code,variable,selector,face,item,count,timeout,"");
        }
    }
    public record Export(String handler, Item item, boolean sample, boolean exact, Map<Item,Long> inputs) {}

    public static LoomProgram compile(String source) throws IOException {
        return new Parser(LoomEncoding.source(source)).compile();
    }

    private static final class Parser {
        private static final Pattern TOKEN = Pattern.compile(
                "\\s+|//[^\\r\\n]*|\"[^\"\\r\\n]*\"|[A-Za-z_][A-Za-z_0-9]*|-?[0-9]+|->|>=|[.(),:;={} ]|.");
        private final Matcher tokens;
        private final String source;
        private String word, alias, order, sequence;
        private final Map<String,List<Op>> functions = new LinkedHashMap<>();
        private final Map<String,Map<Item,Long>> materials = new HashMap<>();
        private final List<Export> exports = new ArrayList<>();
        private Op continuation;
        private final Set<String> numbers = new HashSet<>();
        private final Set<String> devices = new HashSet<>();
        Parser(String source) { this.source=source; tokens=TOKEN.matcher(source); advance(); }

        private void advance() {
            while(tokens.find()) {
                word=tokens.group();
                if (!word.isBlank() && !word.startsWith("//")) return;
            }
            word="";
        }
        private IOException error(String why) {
            int end=word.isEmpty()?source.length():tokens.start();
            return new IOException("LoomScript line "+(1+source.substring(0,end).chars().filter(c->c=='\n').count())+" · "+why);
        }
        private boolean take(String value) {
            if (!word.equals(value)) return false;
            advance(); return true;
        }
        private void expect(String value) throws IOException {
            if (!take(value)) throw error("expected "+value+", got "+word);
        }
        private String name() throws IOException {
            if (!word.matches("[A-Za-z_][A-Za-z_0-9]*")) throw error("expected name");
            String value=word; advance(); return value;
        }
        private String string() throws IOException {
            if (!word.startsWith("\"") || word.length()<2 || !word.endsWith("\"")) throw error("expected string");
            String value=word.substring(1,word.length()-1); advance(); return value;
        }
        private int number(int min,int max) throws IOException {
            return (int) number((long) min, (long) max);
        }
        private long number(long min,long max) throws IOException {
            try {
                long value=Long.parseLong(word);
                if(value<min || value>max) throw error("number outside "+min+".."+max);
                advance(); return value;
            } catch(NumberFormatException e) { throw error("expected integer"); }
        }
        private Item item() throws IOException {
            String raw=string();
            var id=ResourceLocation.tryParse(raw);
            if (!raw.contains(":") || id==null) throw error("expected namespaced item ID");
            var result=BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
            if(result==Items.AIR) throw error("unknown item "+raw);
            return result;
        }
        LoomProgram compile() throws IOException {
            while(take("import")) {
                String path=string();String label=take("as")?name():path.substring(path.lastIndexOf('/')+1);
                if(label.equals(alias) || label.equals(sequence))throw error("duplicate import alias");
                if(path.equals("std/pattern_provider") && alias==null)alias=label;
                else if(path.equals("std/sequence") && sequence==null)sequence=label;
                else throw error("unknown or duplicate import "+path);
                take(";");
            }
            if(alias==null)throw error("import std/pattern_provider required");
            while(take("fn") || take("function")) function();
            expect("step"); expect("publish"); expect("{");
            while(!take("}")) declaration();
            if(!word.isEmpty() || exports.isEmpty()) throw error("expected published targets and end of module");
            List<Export> result=new ArrayList<>();
            for (var e:exports) result.add(new Export(e.handler,e.item,e.sample,e.exact,
                    Map.copyOf(materials.getOrDefault(e.handler,Map.of()))));
            return new LoomProgram(Map.copyOf(functions),List.copyOf(result));
        }
        private void function() throws IOException {
            String fn=name();
            expect("("); order=name(); if(take(":")){expect(alias);expect(".");expect("Order");} expect(")");
            if(take("->"))expect("Int");expect("{");
            devices.clear(); numbers.clear();
            List<Op> ops=new ArrayList<>();
            while(!take("}")) {
                if(ops.size()>=128 || !ops.isEmpty() && ops.getLast().code==Code.RETURN) throw error("unreachable or oversized function");
                ops.add(statement());
                if(continuation!=null) { ops.add(continuation); continuation=null; }
                take(";");
            }
            if(ops.isEmpty() || ops.getLast().code!=Code.RETURN) throw error("expected return");
            if(functions.putIfAbsent(fn,List.copyOf(ops))!=null) throw error("duplicate "+fn);
        }
        private String device() throws IOException {
            String var=name();
            if(!devices.contains(var)) throw error("unknown device "+var);
            return var;
        }
        private void port(String owner,String side) throws IOException { expect(owner); expect("."); expect(side); }
        private Op statement() throws IOException {
            boolean let=take("let");
            String varName="";
            if(let) {
                varName=name(); expect("=");
                if(varName.equals(order) || numbers.contains(varName) || devices.contains(varName)) throw error("duplicate binding");
            }
            if(sequence!=null && take(sequence)) {
                expect(".");String method=name();expect("(");String dev=device();
                if(let && !method.equals("faces") && !method.equals("physical")) throw error("expected a face query");
                if(let) numbers.add(varName);
                if(method.equals("faces")){expect(")");return new Op(Code.SEQUENCE_FACES,dev,"",null,null,0,0,varName);}
                expect(",");
                if(method.equals("physical")){String side=string();if(net.minecraft.core.Direction.byName(side)==null)throw error("invalid side");expect(")");
                    return new Op(Code.SEQUENCE_PHYSICAL,dev,side,null,null,0,0,varName);}
                Code code=switch(method){case "put"->Code.SEQUENCE_PUT;case "take"->Code.SEQUENCE_TAKE;default->throw error("unknown sequence operation");};
                boolean reference=numbers.contains(word);
                String face=reference?"$"+name():word.startsWith("\"")?string():Integer.toString(number(1,128));
                if(!reference && (com.covalent.ifn.sequence.SequenceRecipes.face(face)<1 || com.covalent.ifn.sequence.SequenceRecipes.face(face)>128))throw error("invalid face");
                expect(",");Item item=item();
                long count=take(",")?number(1,Long.MAX_VALUE):1;
                expect(")");
                return new Op(code,dev,face,null,item,count,1200);
            }
            if(let) {
                String var=varName; expect("bind"); expect("("); String selector=string();
                expect(")"); expect("."); expect("one"); expect("("); expect(")");
                if(var.equals(order) || !devices.add(var)) throw error("duplicate binding");
                if(!selector.matches("(name|ip|dns|type):.+")) throw error("unknown selector "+selector);
                return new Op(Code.BIND,var,selector,null,null,0,0);
            }
            if(take("print")) {
                String field="",message="";
                if(take(order)) {
                    expect("."); field=name();
                    if(!field.equals("id") && !field.equals("target")) throw error("unknown order field "+field);
                } else message=string();
                return new Op(Code.PRINT,field,message,null,null,0,0);
            }
            if(take("return")) return new Op(Code.RETURN,"","",null,null,number(Integer.MIN_VALUE,Integer.MAX_VALUE),0);
            if(take("wait")) {
                expect("("); String var=device(); expect("."); expect("output"); expect("."); var face=net.minecraft.core.Direction.DOWN;
                if(take("side")) { face=side(); expect("."); }
                expect("count"); expect("(");
                Item item=item(); expect(")"); expect(">="); long count=number(1,Long.MAX_VALUE); expect(","); int timeout=number(1,72000);
                expect(")"); return new Op(Code.WAIT,var,"",face,item,count,timeout);
            }
            expect("io");
            String var,next=null; Code code; net.minecraft.core.Direction face,nextFace=null;
            if(word.equals(order)) {
                port(order,"input"); expect("to"); var=device(); expect("."); expect("input"); face=optionalSide(net.minecraft.core.Direction.UP); code=Code.SEND;
            } else {
                var=device(); expect("."); expect("output"); face=optionalSide(net.minecraft.core.Direction.DOWN); expect("to");
                if(word.equals(order)) { port(order,"output"); code=Code.COLLECT; }
                else {
                    next=device(); expect("."); expect("input");
                    nextFace=optionalSide(net.minecraft.core.Direction.UP); code=Code.STAGE;
                }
            }
            expect("with"); Item item=item(); expect("x"); long count=number(1,Long.MAX_VALUE);
            int timeout=take("timeout")?number(1,72000):200;
            if(next!=null) continuation=new Op(Code.FORWARD,next,"",nextFace,item,count,timeout);
            return new Op(code,var,"",face,item,count,timeout);
        }
        private net.minecraft.core.Direction optionalSide(net.minecraft.core.Direction fallback) throws IOException {
            if(!take(".")) return fallback;
            expect("side"); return side();
        }
        private net.minecraft.core.Direction side() throws IOException {
            expect("("); var side=net.minecraft.core.Direction.byName(string()); expect(")");
            if(side==null) throw error("expected block face");
            return side;
        }
        private void declaration() throws IOException {
            expect(alias); expect(".");
            if(take("requires")) {
                expect("("); String handler=handler(); expect(","); Item item=item(); expect(",");
                long amount=number(1,Long.MAX_VALUE); expect(")");
                var inputs=materials.computeIfAbsent(handler,k->new LinkedHashMap<>());
                if(inputs.size()>=16 || inputs.putIfAbsent(item,amount)!=null) throw error("duplicate or excessive material");
            } else {
                expect("provide"); expect("(");
                boolean sample=take(alias);
                if(sample) { expect("."); expect("held"); expect("("); }
                Item item=item();
                if(sample) expect(")");
                expect(","); boolean exact=take("true"); if(!exact) expect("false");
                expect(","); String handler=handler(); expect(")");
                if(exports.size()>=32) throw error("too many targets");
                exports.add(new Export(handler,item,sample,exact,Map.of()));
            }
            take(";");
        }
        private String handler() throws IOException {
            String fn=name();
            if(!functions.containsKey(fn)) throw error("unknown handler "+fn);
            return fn;
        }
    }
}
