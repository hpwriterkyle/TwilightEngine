package dev.twilight.samples;

import dev.vellum.engine.dom.*;
import dev.vellum.engine.host.*;
import dev.vellum.engine.paint.Canvas;
import dev.vellum.engine.script.*;
import org.junit.jupiter.api.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import static org.junit.jupiter.api.Assertions.*;

class TemplatesTest implements Host {
    private Document doc;
    public String loadText(String url) { return null; }
    public FontMetrics fonts() { return (text, font) -> text.length() * 8 * font.scale(); }
    public ScriptRuntime createScriptRuntime(Document doc) { return Scripting.rhino().apply(doc); }
    public void reportError(String message, Throwable error) { throw new AssertionError(message, error); }
    public Map<String, Function<Element, ReplacedContent>> replacedElements() {
        Function<Element, ReplacedContent> item = el -> new ReplacedContent() {
            public float intrinsicWidth() { return 16; }
            public float intrinsicHeight() { return 16; }
            public void paint(Canvas canvas, float x, float y, float w, float h) {}
        };
        return Map.of("slot",item, "item",item);
    }
    private void load(String name, String json, int width, int height) throws IOException {
        String ns = name.equals("workshop") ? "krforge" : "krskill";
        String path = "twilight/" + name + ".html";
        try (var stream = getClass().getResourceAsStream("/assets/" + ns + "/" + path)) {
            assertNotNull(stream);
            doc = Document.parse(this, ns + ":" + path, new String(stream.readAllBytes(), StandardCharsets.UTF_8),
                    json, new Viewport(width,height,2));
        }
        doc.frame(0);
        assertNull(doc.error());
    }
    @AfterEach void dispose() { if (doc != null) doc.close(); }

    @Test void workshopChangesOnlyTheTargetAndKeepsNativeSlotOrder() throws IOException {
        load("workshop", """
                {"tab":"REFORGE","target":false,"pending":false,"result":false,"cards":[],"stride":36,"number":1,"pages":1}
                """,600,300);
        for (int height : List.of(300,330,340)) {
            doc.setViewport(600,height,2);
            for (boolean target : List.of(false,true,false)) {
                doc.patch("target", Boolean.toString(target));
                doc.frame(height);
                assertNull(doc.error());
                var boxes = new HashMap<Integer,float[]>();
                for (var el : doc.querySelectorAll("slot")) {
                    int id = Integer.parseInt(el.getAttribute("index"));
                    assertNull(boxes.put(id,el.getBoundingClientRect()));
                }
                assertEquals(target ? 40 : 39, boxes.size());
                assertEquals(target,boxes.containsKey(19));
                for (int id : new int[]{10,12,14}) assertEquals(26, boxes.get(id)[2], 0.01f);
                for (int i=0; i<36; i++) {
                    int top = i<27 ? height-81+i/9*18 : height-23;
                    assertArrayEquals(new float[]{10+i%9*18,top-1,18,18}, boxes.get(54+i), 0.01f);
                }
            }
        }
    }

    @Test void iconsCooldownAndManaAreDistinct() throws IOException {
        load("skills", """
                {"cells":[{"key":"R","empty":true,"low":false,"timer":""},
                {"key":"V","empty":false,"low":true,"timer":"","item":"minecraft:book","components":"{}"},
                {"key":"G","empty":false,"low":true,"timer":"2.1","item":"minecraft:iron_sword","components":"{custom_model_data:47}"}]}
                """,320,240);
        assertEquals(3,doc.querySelectorAll(".cell").size());
        assertEquals(2,doc.querySelectorAll("item").size());
        assertEquals("{custom_model_data:47}",doc.querySelectorAll("item").get(1).getAttribute("components"));
        assertEquals("",doc.querySelector(".veil").textContent());
        assertEquals("2.1",doc.querySelectorAll(".veil").get(1).textContent());
        assertEquals(1,doc.querySelectorAll(".empty").size());
    }

    @Test void targetsScaleAroundTheirProjectedAnchorAndCanDisappear() throws IOException {
        load("targets", """
                {"attachments":[],"targets":[{"name":"Cow","x":30,"y":55,"scale":0.5,"hp":65,"trail":80,"percent":45}]}
                """,480,270);
        assertArrayEquals(new float[]{30,55,92.5f,11},doc.querySelector(".target").getBoundingClientRect(),0.1f);
        assertEquals(32.5f,doc.querySelector(".health").getBoundingClientRect()[2],0.1f);
        assertEquals(40,doc.querySelector(".trail").getBoundingClientRect()[2],0.1f);
        assertEquals("45%",doc.querySelector(".percent").textContent());
        doc.patch("targets","[]");doc.frame(100);
        assertNull(doc.error());
        assertNull(doc.querySelector(".target"));
    }

    private void hit(String css, String action) {
        var el=doc.querySelector(css);
        assertNotNull(el,css);
        float[] r=el.getBoundingClientRect();
        var result=doc.hitTest(r[0]+r[2]/2,r[1]+r[3]/2);
        assertNotNull(result,css+Arrays.toString(r));
        var target=result.element();
        while(target!=null && target.getAttribute("data-action")==null)target=target.parentElement();
        assertNotNull(target,css+Arrays.toString(r));
        assertEquals(action,target.getAttribute("data-action"),css+Arrays.toString(r));
    }
    @Test void workshopCardsHaveIndependentLocksAndComparison() throws IOException {
        load("workshop", """
                {"tab":"REFORGE","target":false,"pending":false,"result":true,"stride":41,"number":1,"pages":2,
                 "cards":[{"index":0,"active":true,"label":"前缀","prefix":true,"locked":false,"changed":true,"before":"3","after":"7"}]}
                """,600,300);
        hit("#strengthen","tab:STRENGTHEN"); hit("#execute","execute"); hit("#next","next");
        hit(".card","select"); hit(".card button","toggle");
        assertEquals("0",doc.querySelector(".card button").getAttribute("data-id"));
        assertEquals("7",doc.querySelector(".changed").textContent());
        assertArrayEquals(new float[]{35,62,26,26},doc.querySelector("slot").getBoundingClientRect(),0.01f);
    }
    private void jobs() throws IOException {
        load("jobs", """
                {"x":6,"y":6,"w":518,"h":340,"pending":false,"attack":false,"sockets":false,"exchange":false,"picker":false,
                 "attacks":true,"rageToggle":false,"page":"JOBS","heading":"职业与技能 · 职业","current":false,"canSelect":true,
                 "dialog":false,"tabs":[{"label":"职业","id":"JOBS","active":true},{"label":"技能镶嵌","id":"SOCKETS","active":false}],
                 "entries":[{"name":"守护者","index":0,"active":true,"subtitle":"查看介绍","tip":"守护者","empty":false,"item":"minecraft:book","components":"{}"}],
                 "loadout":[{"empty":true,"index":0,"label":"R","tip":"","locked":false,"active":true}],
                 "inventory":[],"catalog":[],"rows":[],"details":[{"text":"守护者","color":"#ffead2"}],"notice":""}
                """,530,352);
    }
    @Test void careerAndModalUseTheActualDom() throws IOException {
        jobs(); hit("#SOCKETS","tab"); hit("#select","select"); hit(".entry item","entry"); hit(".binding .square","slot");
        hit("#auto","auto"); hit("#attacks","attacks");
        assertEquals("守护者",doc.querySelector(".name").textContent());
        doc.patch("purchase","true"); doc.patch("caption","\"确认购买\""); doc.patch("message","[]"); doc.patch("dialog","true"); doc.frame(1);
        assertNull(doc.error()); hit(".choices button","dismiss"); hit(".choices button:last-child","confirm"); hit("#select","modal");
    }
    @Test void socketsAndInventoryAreIndependentHitTargets() throws IOException {
        jobs(); doc.patch("page","\"SOCKETS\""); doc.patch("entries","[]");doc.patch("sockets","true");
        doc.patch("material","false"); doc.patch("chosen","false"); doc.patch("bound","false");doc.patch("locked","false");
        doc.patch("columns","9"); doc.patch("size","20"); doc.patch("target","0");
        doc.patch("rows","""
                [{"index":0,"vacant":true,"active":false,"tip":"","supports":[]}]
                """);
        doc.patch("inventory","""
                [{"index":9,"empty":true,"tip":"","count":0,"active":false},{"index":10,"empty":true,"tip":"","count":0,"active":false}]
                """);
        doc.frame(1); assertNull(doc.error()); hit(".gem .square","socket"); hit(".bag .square","bag");
        assertEquals(20,doc.querySelectorAll(".bag .square").get(1).getBoundingClientRect()[0]-doc.querySelector(".bag .square").getBoundingClientRect()[0],0.01);
    }
    @Test void autoAttackKeepsTheEntireVanillaSlotOrder() throws IOException {
        load("auto","{\"title\":\"自动攻击设置\",\"inventory\":\"背包\"}",176,168);
        var slots=doc.querySelectorAll("slot"); assertEquals(63,slots.size());
        for(int i=0;i<63;i++) {
            assertEquals(String.valueOf(i),slots.get(i).getAttribute("index"));
            int top=i<27?17+i/9*18:i<54?84+(i-27)/9*18:142;
            assertArrayEquals(new float[]{7+i%9*18,top,18,18},slots.get(i).getBoundingClientRect(),0.01f);
        }
    }
    @Test void cursorRemainsAnHtmlItem() throws IOException {
        load("cursor","{\"item\":\"minecraft:emerald\",\"components\":\"{}\"}",16,16);
        assertEquals("minecraft:emerald",doc.querySelector("#cursor item").getAttribute("id"));
        assertArrayEquals(new float[]{0,0,16,16},doc.querySelector("item").getBoundingClientRect(),0.01f);
    }
    @Test void bothAttachmentLayersUseHtmlIncludingAnimatedFill() throws IOException {
        load("targets", """
                {"targets":[],"attachments":[
                 {"x":10,"y":20,"scale":1,"self":true,"width":176,"rows":[
                    {"name":"冰冻","symbol":"雪","label":"5/10","color":"#55ffff","height":20,"alpha":1,"fill":50,"pulse":0}]},
                 {"x":200,"y":60,"scale":0.5,"self":false,"width":148,"rows":[
                    {"name":"火焰","symbol":"火","label":"已触发 1s","color":"#ff5555","height":20,"alpha":1,"fill":100,"pulse":0.6}]}]}
                """,480,270);
        assertEquals(2,doc.querySelectorAll(".effect").size());
        assertEquals(1,doc.querySelectorAll(".pulse").size());
        assertEquals("附着积蓄",doc.querySelector(".self .heading").textContent());
        var meters=doc.querySelectorAll(".meter div");
        assertEquals((176-12-21)/2f,meters.getFirst().getBoundingClientRect()[2],0.1f);
        assertEquals((148-21)/2f,meters.getLast().getBoundingClientRect()[2],0.1f);
        doc.patch("attachments","[]"); doc.frame(1);
        assertNull(doc.querySelector(".attachment"));
    }
    @Test void originalLoadoutGeometryAtMinimumAndMaximumFrameSize() throws IOException {
        jobs();
        for (int count : List.of(5,7)) {
            String cell="{\"empty\":true,\"label\":\"R\",\"tip\":\"\",\"locked\":false,\"active\":false,\"index\":0}";
            doc.patch("loadout","["+String.join(",",Collections.nCopies(count,cell))+"]");
            for (int w : List.of(518,628,780)) {
                int h=w==780?440:340;
                doc.setViewport(w+12,h+12,2); doc.patch("w",String.valueOf(w)); doc.patch("h",String.valueOf(h)); doc.frame(1);
                assertNull(doc.error());
                var icons=doc.querySelectorAll(".binding .square"); var keys=doc.querySelectorAll(".binding button");
                assertEquals(count,icons.size()); assertEquals(count,keys.size());
                for(int i=0;i<count;i++) {
                    float[] r=icons.get(i).getBoundingClientRect(), key=keys.get(i).getBoundingClientRect();
                    assertEquals(40,r[2],0.1f); assertEquals(40,r[3],0.1f);
                    assertEquals(h+6-132,r[1],0.1f); assertEquals(h+6-85,key[1],0.1f);
                    assertEquals(r[0]+20,key[0]+key[2]/2,1.1f);
                    assertEquals("slot",doc.hitTest(r[0]+20,r[1]+20).element().parentElement().getAttribute("data-action"));
                }
            }
        }
    }
}
