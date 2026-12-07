// Derlenen sayfadaki her <script> bloğu ayrıştırılabilmeli (tek bir sözdizimi hatası tüm uygulamayı durdurur)
const test=require("node:test"), assert=require("node:assert"), fs=require("fs"), {execSync}=require("child_process");
test("derlenen sayfada sözdizimi hatası yok", ()=>{
  execSync("python3 tools/build.py", {stdio:"ignore"});
  for (const f of ["ex30-reader.html"]){
    const h=fs.readFileSync(f,"utf8"), re=/<script>([\s\S]*?)<\/script>/g; let m, i=0;
    while ((m=re.exec(h))){ assert.doesNotThrow(()=>new Function(m[1]), `${f} script ${i}`); i++; }
    assert.ok(i>0);
  }
});
