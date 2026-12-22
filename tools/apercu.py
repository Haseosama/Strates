"""Teste l'interface dans Chromium avec un faux pont Android et produit les captures de docs/."""
import pathlib, sys
from playwright.sync_api import sync_playwright
R = pathlib.Path(__file__).resolve().parent.parent
U = (R / "app/assets/index.html").as_uri()
MOCK = """window.calls=[];window.L=%s;const now=Date.now();
window.Native={state:()=>JSON.stringify({listen:L,calls:true,sms:true,contacts:true,days:90,xiaomi:true,relay:true,apps:[{pkg:'a',app:'WhatsApp',n:3,hidden:false,icon:''}]}),
load:()=>JSON.stringify(window.D||[]),canReply:k=>k==='k1',reply:(...a)=>{calls.push(['reply',...a]);return true},tick(){},
open:(...a)=>calls.push(['open',...a]),ask:w=>calls.push(['ask',w]),hide:(...a)=>calls.push(['hide',...a]),days:n=>calls.push(['days',n]),remove:i=>calls.push(['remove',i]),clear:()=>calls.push(['clear'])};
const b=(o)=>Object.assign({src:'n',pkg:'a',app:'WhatsApp',cat:'msg',group:'',av:'',pic:'',key:'',icon:'',out:false},o);
window.D=[b({id:'n1',who:'<img src=x onerror=window.XSS=1>',text:'<b>gras</b>',t:now-6e4,key:'k1'}),
b({id:'n2',pkg:'sms',app:'Messages',who:'Zoé',text:'coucou',t:now-12e4}),b({id:'s1',src:'s',pkg:'sms',app:'SMS',who:'Zoé',text:'coucou',t:now-121e3,num:'06'}),
b({id:'s2',src:'s',pkg:'sms',app:'SMS',who:'zoe',text:'ancien',t:now-9e6,num:'06'})];"""
with sync_playwright() as p:
    b = p.chromium.launch()
    err = []
    def page(mock=None, w=412, h=915):
        c = b.new_context(viewport={"width": w, "height": h}, device_scale_factor=2, has_touch=True, locale="fr-FR", timezone_id="Europe/Paris")
        g = c.new_page(); g.on("pageerror", lambda e: err.append(str(e))); g.on("console", lambda m: m.type == "error" and err.append(m.text))
        if mock is not None: g.add_init_script(MOCK % mock)
        g.goto(U); g.evaluate("onInsets(36,20,0,0)"); g.wait_for_timeout(500); return g
    shot = lambda g, n: g.screenshot(path=str(R / f"docs/{n}.png"))
    g = page(); shot(g, "fil")
    g.mouse.move(180, 400); g.mouse.down(); [g.mouse.move(180, 400 + 14 * i) for i in range(1, 16)]; g.mouse.up(); g.wait_for_timeout(2500)
    x = g.evaluate("pos"); assert x >= 2 and x % 1 == 0, x
    g.evaluate("go(1)"); g.wait_for_timeout(900); shot(g, "photo")
    g.evaluate("go(0)"); g.wait_for_timeout(900); g.get_by_role("button", name="Historique").first.click(); g.wait_for_timeout(500); shot(g, "personne")
    assert g.evaluate("onBack()") is True and g.evaluate("person") is None
    g.click("#find"); g.fill("#q", "mediath"); g.wait_for_timeout(300); assert g.evaluate("view.length") == 1; g.evaluate("onBack()")
    g.mouse.move(300, 500); g.mouse.down(); g.mouse.move(120, 505, steps=5); g.mouse.up(); assert g.evaluate("tab") == "msg"
    g = page("true"); assert g.evaluate("view.map(m=>m.id).join()") == "n1,n2,s2"
    assert g.evaluate("window.XSS") is None
    g.evaluate("setTab('social')"); assert "Pas encore" in g.inner_text("#void")
    g.evaluate("D.push({...D[0],id:'n9',pkg:'com.instagram.android',app:'Instagram',who:'Ana',text:'mp'});reload()"); assert g.evaluate("view.map(m=>m.id).join()") == "n9"
    g.evaluate("state.listen=false;D.pop();L=false;reload()"); assert "coupé" in g.inner_text("#void"); g.evaluate("L=true;reload();setTab('fil')")
    g.get_by_role("button", name="Répondre").first.click(); g.fill("textarea", "salut"); g.click("text=Envoyer")
    assert g.evaluate("calls[0].slice(0,3).join()") == "reply,k1,salut"
    g.evaluate("go(1)"); g.wait_for_timeout(800); g.mouse.click(180, 600); g.wait_for_timeout(100); g.click("text=Tout voir avec"); assert g.evaluate("view.length") == 2
    g.evaluate("onBack()"); g.click("#gear"); g.wait_for_timeout(200); shot(g, "reglages")
    g.click("text=Pleines"); assert g.evaluate("document.body.className") == "plain"; g.click("text=Verre")
    g = page("false"); shot(g, "accueil"); g.click("text=Donner accès"); assert g.evaluate("calls[0][1]") == "listen"
    g = page(None, 915, 412); shot(g, "paysage")
    print("erreurs :", err); sys.exit(bool(err))
