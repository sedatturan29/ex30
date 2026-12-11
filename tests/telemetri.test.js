const test=require("node:test"), assert=require("node:assert/strict");
const {load,read}=require("./_load");
const src=read("panel.html");
function block(a,b){
  const i=src.indexOf(a), j=src.indexOf(b,i);
  assert.ok(i>=0 && j>i);
  return src.slice(i,j);
}
const schema=block("const LOG_COLS =", "const AA_KEYS=")+block("const TG_PRIVATE =", "let tgQ =");
const {LOG_COLS,LOG_V2,tgRow,tgColumns}=new Function(schema+"return {LOG_COLS,LOG_V2,tgRow,tgColumns}")();

test("Telegram: eski/yeni başlık, koordinatlar ve özel alanlar",()=>{
  for (const s of [{},{schema:2}]){
    const cols=s.schema?LOG_V2:LOG_COLS;
    const row=["zaman",...cols.map(([k])=>k),"private-extra"].join(",");
    const fields=tgRow(s,row).split(","),names=tgColumns();
    assert.equal(fields.length,names.length);
    assert.equal(new Set(names).size,names.length);
    for(const k of ["lat","lon","odo","private-extra"]) assert.ok(!fields.includes(k));
    assert.equal(fields[names.indexOf("irtifa_m")],"alt");
    assert.equal(fields[names.indexOf("boylamsal_ivme_g_aday")],"lacc");
    assert.equal(fields[names.indexOf("obd_guc_kW")],s.schema?"obd_kw":"");
  }
});
test("Konum ve ham veri taşıyan eski Telegram kuyruğu ağdan önce engellenir",async()=>{
  const {tgCall}=load("panel.html",["tgCall"]);
  for(const text of ["zaman,enlem,boylam\n1,2,3","base64:abcd",'{"lat":0,"lon":0}',"zaman,ham_obd\n1,123"]){
    assert.equal((await tgCall("sendDocument",{},{text})).ok,false);
  }
  assert.equal((await tgCall("sendPhoto",{})).ok,false);
});
test("Yerel ham teşhis varsayılan kapalı, yalnız belirlenen ünite ve kodlar",()=>{
  const {captureDid,pcfg,diagPending,localCsv}=load("panel.html",["captureDid","extraColumns","localCsv"],
    schema+'const BMS={tx:"1DD01635"},pcfg={},logSess={src:"obd"},diagPending=[],hex=b=>b.join(" ");',["pcfg","diagPending"]);
  const add=(tx,did)=>captureDid(tx,did,[1,2],42);
  add("1DD01635","4802");
  pcfg.logRaw=true;
  add("1DD01635","F190"); add("other","E348"); add("1DD01637","E348");
  assert.deepEqual(diagPending,["42:1DD01637:E348:1 2"]);
  assert.match(localCsv({schema:2},[{text:"row\n",diag:diagPending}]),/ham_obd\nrow,42:1DD01637:E348/);
});
test("Güç seçimi, güncellik ve aynı örnekten tork",()=>{
  const {powerAt,torqueCalc,valT,vals}=load("panel.html",["fresh","powerAt","torqueCalc"],`
    const running=true,sign=1,aaosPower=()=>12,carT={EV_BATTERY_INSTANTANEOUS_CHARGE_RATE:8000};
    const vals={volt:400,cur:20,rpm:1500},valT={volt:9900,cur:9900,rpm:8100};`,["valT","vals"]);
  const p=powerAt(10000); assert.equal(p.obd,8); assert.equal(p.selected,12);
  vals.kw=p.selected; valT.kw=p.time;
  assert.equal(torqueCalc(10000).toFixed(3),"68.755");
  valT.rpm=9900; assert.equal(torqueCalc(10000),null);
  assert.equal(powerAt(11000).source,"OBD");
  assert.equal(powerAt(13000).selected,null);
  valT.cur=11500; assert.equal(powerAt(12000).obd,null);
});
test("Örnek sayısı ile başarılı çoklu yanıt sayısı ayrı ölçülür",()=>{
  const {rate10}=load("panel.html",["rate10"]);
  assert.equal(rate10([1,2,9999,10000,10000],10002),0.3);
});
test("Tüketim farkı yönü, sınırlar, rejen ve duruş",()=>{
  const {ecoReading}=load("app.html",["ecoReading"]);
  assert.equal(ecoReading(12,18,50).offset,-25);
  assert.equal(ecoReading(48,18,50).offset,50);
  assert.equal(ecoReading(-5,18,50).state,"regen");
  assert.equal(ecoReading(14,18,0).state,"idle");
  assert.equal(ecoReading(12,null,50).d,null);
});

test("İsteğe bağlı eski alan sırası korunur, yeni alanlara ölçüm yaşı eklenir",()=>{
  const {extraColumns}=load("panel.html",["extraColumns"]);
  const extra=[{id:"custom",name:"deneme"}];
  assert.deepEqual(extraColumns({extra}),extra);
  assert.deepEqual(extraColumns({schema:2,extra}).map(e=>e.id),["custom","age_custom"]);
});
test("Sürüş ekranında kesintisiz dolgu, ortalama işareti dışarıda",()=>{
  const css=read("app.html").split("  .dv-led{")[1].split("  @media")[0];
  assert.doesNotMatch(css,/repeating-linear-gradient/);
  assert.match(css,/bottom:calc\(100%/);
});
