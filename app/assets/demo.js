/* Exemple fictif affiché tant que l'accès n'est pas donné, si on le demande. */
function demoItems() {
  const now = Date.now(), H = 36e5, out = [];
  const pic = "data:image/svg+xml," + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 520"><rect width="800" height="520" fill="#20304a"/><circle cx="590" cy="150" r="60" fill="#f6d9a0"/><path d="M0 380 180 210 330 340 470 230 800 420V520H0Z" fill="#3f6b7d"/><path d="M0 450 260 340 520 440 800 360V520H0Z" fill="#17222f"/></svg>');
  const add = (h, cat, app, who, text, x) => out.push(Object.assign({ id: "d" + out.length, src: "n", pkg: "demo." + app, app, cat, who, group: "", text, t: now - h * H, out: false, av: "", pic: "", key: "", icon: "", demo: true }, x));
  add(.1, "msg", "WhatsApp", "Léa Martin", "On se retrouve devant la gare à 20 h ? J'apporte les lampes.");
  add(.9, "social", "Instagram", "Atelier Nord", "a aimé ta photo et 12 autres personnes aussi.", { pic });
  add(2.2, "call", "Appel", "Papa", "", { src: "c", ctype: 3, num: "0600000000" });
  add(3.1, "mail", "Gmail", "Médiathèque", "Tes réservations sont prêtes\nDeux ouvrages t'attendent à l'accueil jusqu'au 4 janvier. Pense à prendre ta carte.");
  add(4.4, "msg", "SMS", "Léa Martin", "Je pars du boulot, je te dis quand j'arrive", { src: "s", num: "0600000001" });
  add(5.6, "msg", "Signal", "Karim", "Le lien pour samedi : tout est dedans, dis-moi si l'horaire te va.", { group: "Rando du samedi" });
  add(7.3, "other", "Météo", "Pluie en fin de journée", "Averses attendues entre 17 h et 19 h.");
  add(8.8, "msg", "WhatsApp", "Léa Martin", "Parfait, à ce soir !", { out: true });
  add(10.2, "call", "Appel", "Léa Martin", "", { src: "c", ctype: 1, dur: 372, num: "0600000001" });
  add(12.5, "social", "Bluesky", "Inès Roche", "t'a mentionné : « le meilleur spot de la région, sans hésiter »");
  const w = ["Léa Martin", "Karim", "Papa", "Inès Roche", "Sofiane", "Maman"], s = ["Tu as vu le message de Karim ?", "Bien rentré ?", "Je te rappelle demain matin.", "Super les photos d'hier, tu m'enverras les originales ?", "Ok pour dimanche midi.", "Tu peux me redonner l'adresse ?", "Bonne nuit"];
  const a = [["msg", "WhatsApp"], ["msg", "SMS"], ["social", "Instagram"], ["mail", "Gmail"]];
  for (let i = 0; i < 70; i++) { const k = a[i * 7 % 4]; add(15 + i * 3.7, k[0], k[1], w[i * 5 % 6], s[i * 3 % 7]); }
  return out;
}
