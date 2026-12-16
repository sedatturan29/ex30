const test=require("node:test"), assert=require("node:assert/strict");
const {load,read}=require("./_load");
const src=read("panel.html");
function block(a,b){
  const i=src.indexOf(a), j=src.indexOf(b,i);
  assert.ok(i>=0 && j>i);
  return src.slice(i,j);
}
const schema=block("const LOG_COLS =", "const AA_KEYS=")+block("const TG_PRIVATE =", "let tgQ =");
const {LOG_COLS,LOG_V2,LOG_V3,tgRow,tgColumns}=new Function(schema+"return {LOG_COLS,LOG_V2,LOG_V3,tgRow,tgColumns}")();

test("Telegram: eski/yeni başlık, koordinatlar ve özel alanlar",()=>{
  for (const s of [{}, {schema:2}, {schema:3}]){
    const cols=s.schema===3?LOG_V3:s.schema?LOG_V2:LOG_COLS;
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

test("Değişime bağlı AAOS durumları korunur, hız eskiyince boş kalır",()=>{
  const {stampLog,onChange}=load("panel.html",["onChange","fresh","stampLog"],`
    const AGE_COLS=["a_gear","a_spd","a_chg","a_port","a_pb"].map(k=>["age_"+k]);
    const gpsStatus=()=>"bekleniyor", logSess={},sensorTime=k=>k==="a_pb"?null:100;
  `);
  const v={a_gear:8,a_spd:90,a_chg:0,a_port:0,a_pb:1};
  stampLog(v,4000100,{});
  assert.equal(v.a_gear,8); assert.equal(v.age_a_gear,4000000);
  assert.equal(v.a_chg,0); assert.equal(v.a_port,0);
  assert.equal(v.a_spd,null); assert.equal(v.a_pb,null);
  assert.ok(!onChange.has("a_kw"));
});

test("Güç seçiminde en yakın zaman, 500 ms sınırı ve güncellik",()=>{
  const {matchPower}=load("panel.html",["fresh","matchPower"]);
  const ring=[{t:8000,p:4,source:"AAOS"},{t:8100,p:2,source:"OBD"},{t:9800,p:7,source:"AAOS"}];
  assert.equal(matchPower(10000,8090,ring).p,2);
  assert.equal(matchPower(10000,8600,ring).p,2);
  assert.equal(matchPower(10000,8601,ring),null);
  assert.equal(matchPower(11000,8000,ring),null);
});

test("Enerjide kaynaklar, tekrarlar, rejen ve kesintiler",()=>{
  const {integrateEnergy}=load("panel.html",["energyLast","integrateEnergy"]);
  const a={start:1000};
  for (const [t,p] of [[1,50],[1000,36],[2000,0],[2000,90],[1500,100],[8000,-36],[9000,0]]) integrateEnergy(a,"aaos",t,p);
  integrateEnergy(a,"obd",1000,36); integrateEnergy(a,"obd",2000,36);
  assert.deepEqual(a.aaos,{kWh:0,ms:2000});
  assert.deepEqual(a.obd,{kWh:0.01,ms:1000});
});

test("Adaptör gecikmesi yavaş grubu sınırlar, ivme hızlı kalır",()=>{
  const {slowEvery,DRIVE_FAST,PERF_FAST}=load("panel.html",["slowEvery","DRIVE_FAST","PERF_FAST"]);
  assert.deepEqual([20,90,179,180,2500,50].map(slowEvery),[1,2,2,3,3,1]);
  assert.ok(DRIVE_FAST.has("lacc") && PERF_FAST.has("lacc"));
});

test("GPS izni, kapalı sağlayıcı, güncel irtifa ve sinyal kaybı",()=>{
  const {gpsStatus,geo,parent}=load("panel.html",["fresh","gpsStatus"],`
    const geo={t:0},parent={},window={parent},geoIssue="irtifa geçerli",geoError=null;
  `,["geo","parent"]);
  parent.__gpsState="permission"; assert.match(gpsStatus(9000),/izni/);
  parent.__gpsState="disabled"; assert.equal(gpsStatus(9000),"GPS kapalı");
  parent.__gpsState="waiting"; geo.t=8100;
  assert.equal(gpsStatus(9000),"irtifa geçerli");
  assert.equal(gpsStatus(15000),"veri kesildi");
});

test("Kapalı otoparkta eski GPS hızı tüketim üretmez, araç hızına öncelik verilir",()=>{
  const {instCons,gpsSpeed,gpsAltitude,cons60,geo,clock,car}=load("panel.html",
    ["fresh","gpsSpeed","gpsAltitude","instCons","cons60"],`
    const clock={t:10000},Date={now:()=>clock.t},geo={t:10000,spd:72,alt:50,altT:10000};
    const car={v:null},carSpeed=()=>car,powerAt=()=>({selected:18}),icBuf=[];
    `,["geo","clock","car"]);
  for(let i=0;i<4;i++){instCons();clock.t+=1000}
  assert.equal(instCons(),25);
  clock.t+=1000;
  assert.equal(gpsSpeed(clock.t),null); assert.equal(gpsAltitude(clock.t),null);
  assert.equal(instCons(),null); assert.equal(cons60(),null);
  clock.t+=60000; assert.equal(instCons(),null);
  car.v=36;
  for(let i=0;i<5;i++){instCons();clock.t+=1000}
  assert.equal(instCons(),50);
  geo.t=clock.t; assert.equal(instCons(),50);
});

test("Telefon GPS yedeği koordinat içermez, gecikmiş ve hatalı örnekler reddedilir",()=>{
  const code=block("let ownFix=null;", "function gpsStatus(now)");
  const {w,geo,time}=new Function(`
    const w={},window=w,geo={},time={now:10000},Date={now:()=>time.now},
      REPLAY={on:false},MIRROR=false,accs=()=>[],inPark=()=>false,render=()=>{},
      updateAltitude=(h,t)=>{geo.alt=h;geo.altT=t};
    let geoIssue,geoError;
    ${block("function fresh(","function sensorFresh(")}
    ${code}
    ownFix={t:9900,lat:1,lon:2,spd:52,alt:12,acc:4};
    return {w,geo,time};
  `)();
  const m=w.ex30PhoneFix();
  assert.deepEqual(m,{age:100,spd:52,alt:12,acc:4});
  for(const bad of [{acc:41},{age:-1},{age:4900},{age:NaN},{spd:Infinity,alt:null}])
    w.ex30UsePhone({...m,...bad},100);
  w.ex30UsePhone(m,2200); assert.equal(geo.spd,undefined);
  w.ex30UsePhone(m,100); assert.equal(geo.spd,52); assert.equal(geo.t,9800);
  time.now+=6000; assert.equal(w.ex30PhoneFix(),null);
  w.ex30DropPhone(); assert.equal(geo.spd,null);
  Object.assign(geo,{t:time.now,spd:0});
  w.ex30UsePhone(m,100); assert.equal(geo.spd,0);
});

test("Oturum boyutu eski kayıtlarda ve yerel teşhiste",()=>{
  const {logBytes}=load("panel.html",["logBytes"]);
  assert.equal(logBytes({bytes:1536}),1536);
  assert.equal(logBytes({bytes:1536,diagBytes:2048}),3584);
});
