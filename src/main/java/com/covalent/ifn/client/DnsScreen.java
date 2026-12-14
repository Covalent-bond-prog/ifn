package com.covalent.ifn.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.*;
import com.covalent.ifn.menu.DnsMenu;
import com.covalent.ifn.net.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class DnsScreen extends AEBaseScreen<DnsMenu> {
    private final List<String[]> records=new ArrayList<>();
    private final List<AbstractWidget> rowWidgets=new ArrayList<>();
    private static final int PAGE=4;
    private int first,version;
    private String domain="",error="";
    private AETextField domainField;

    public DnsScreen(DnsMenu menu,Inventory player,Component title,ScreenStyle style) {
        super(menu,player,title,style);
        setTextContent("dialog_title",title);
        for(String label:List.of("domain","host","ip")) setTextContent(label,tr(label));
        widgets.addButton("add",tr("add"),()->{
            if(version==0)return;
            records.add(new String[]{"",""});
            first=(records.size()-1)/PAGE*PAGE;
            rebuild();
        });
        widgets.addButton("previous",Component.literal("‹"),()->page(-1));
        widgets.addButton("next",Component.literal("›"),()->page(1));
        widgets.addButton("save",tr("save"),this::submit);
        widgets.addButton("reload",tr("reload"),menu::reload);
    }
    private static Component tr(String key){return Component.translatable("gui.ifn.dns."+key);}
    private void page(int delta){
        int next=first+PAGE*delta;
        if(next>=0 && next<records.size()) {first=next;rebuild();}
    }
    @Override protected void init(){
        super.init();
        domainField=field(8,32,208,253,domain,"factory.test",s->domain=s);
        rebuild();
    }
    private AETextField field(int x,int y,int width,int limit,String value,String placeholder,Consumer<String> set){
        var f=new AETextField(style,font,leftPos+x,topPos+y,width,18);
        f.setBordered(false); f.setMaxLength(limit); f.setValue(value);
        f.setPlaceholder(Component.literal(placeholder)); f.setResponder(set); addRenderableWidget(f);
        return f;
    }
    private void rebuild(){
        if(rowWidgets.contains(getFocused())) setFocused(null);
        for(var widget:rowWidgets) removeWidget(widget);
        rowWidgets.clear();
        for(int i=first;i<Math.min(records.size(),first+PAGE);i++){
            int index=i,y=75+(i-first)*20;
            var row=records.get(i);
            rowWidgets.add(field(8,y,93,253,row[0],"press",s->row[0]=s));
            rowWidgets.add(addRenderableWidget(new Ipv4Field(style,font,leftPos+103,topPos+y,103,tr("ip"),row[1],s->row[1]=s)));
            var remove=new IconButton(b->{
                records.remove(index);first=Math.min(first,Math.max(0,records.size()-1)/PAGE*PAGE);rebuild();
            }) {
                @Override protected Icon getIcon(){return Icon.CLEAR;}
                @Override public List<Component> getTooltipMessage(){return List.of(tr("remove"));}
            };
            remove.setPosition(leftPos+210,topPos+y); remove.setWidth(16); remove.setHeight(16);
            addRenderableWidget(remove); rowWidgets.add(remove);
        }
    }
    @Override protected void updateBeforeRender(){
        super.updateBeforeRender();
        var m=getMenu();
        if(domainField!=null && m.revision!=version){
            version=m.revision; records.clear(); first=0; domain=""; error="";
            if(!m.config.isEmpty()){
                var zone=DnsZone.parse(m.config);domain=zone.domain();
                zone.addresses().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).forEach(e->{
                    String host=e.getKey().equals(zone.domain()) ? "@" : e.getKey().substring(0,e.getKey().length()-zone.domain().length()-1);
                    records.add(new String[]{host,DeviceAddress.text(e.getValue())});
                });
            }
            domainField.setValue(domain);rebuild();
        }
        setTextContent("state",tr(m.online?"online":"offline"));
        setTextContent("page",Component.literal((1+first/PAGE)+" / "+Math.max(1,(records.size()+PAGE-1)/PAGE)));
        setTextContent("notice",message(error.isEmpty()?m.feedback:error));
    }
    private static Component message(String code) {
        if(code.startsWith("E_DNS_")){
            String[] parts=code.split(": ",2);
            String key="gui.ifn.dns."+parts[0].substring(6).toLowerCase(java.util.Locale.ROOT);
            return Component.translatable(key,parts.length==2?parts[1]:"");
        }
        return Component.translatable(code);
    }
    private void submit(){
        if(version==0)return;
        error="";
        if(domain.isBlank() && records.isEmpty()){getMenu().submit("");return;}
        try{
            String zone=DnsZone.name(domain.strip());
            StringBuilder draft=new StringBuilder("zone ").append(zone);
            for(int i=0;i<records.size();i++){
                var row=records.get(i);
                String host=row[0].strip();
                int ip;
                try {
                    DnsZone.recordName(host, zone);
                    ip=DeviceAddress.parse(row[1]);
                    if((ip>>>24)==0 || (ip>>>24)==127 || (ip>>>28)>=14) throw new IllegalArgumentException();
                } catch(IllegalArgumentException invalid) {
                    error=Component.translatable("gui.ifn.dns.bad_row",i+1).getString();
                    first=i/PAGE*PAGE;rebuild();return;
                }
                draft.append("\nA ").append(host).append(' ').append(DeviceAddress.text(ip));
            }
            String data=draft.toString();
            if(data.length()>16000) {error=tr("full").getString();return;}
            DnsZone.parse(data); getMenu().submit(data);
        }catch(IllegalArgumentException e){error=Component.translatable(e.getMessage()).getString();}
    }
}
