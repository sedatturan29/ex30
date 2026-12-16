const test = require("node:test");
const assert = require("node:assert/strict");
const {load} = require("./_load");

test("Ayarlar Android ve AAOS paketinin sürümünü gösterir",()=>{
  const {readerVersion}=load("panel.html",["readerVersion"],'const AB=()=>({readerVersion:()=>"3.2.1"});');
  assert.equal(readerVersion("2.230"),"3.2.1");
});

test("Ayarlar iOS paketini veya çevrimdışı web sürümünü gösterir",()=>{
  const {readerVersion,parent}=load("panel.html",["readerVersion"],
    'const AB=()=>null,parent={},window={parent};',["parent"]);
  assert.equal(readerVersion("2.230"),"2.230");
  parent.__readerVersion="3.0.1";
  assert.equal(readerVersion("2.230"),"3.0.1");
});

test("Sürüm köprüsü yanıt vermese de gömülü sürüm korunur",()=>{
  const {readerVersion}=load("panel.html",["readerVersion"],'const AB=()=>{throw Error()};');
  assert.equal(readerVersion("2.230"),"2.230");
});

test("Dağıtılan web dosyasında Ayarlar sürümü VERSION ile eşleşir",()=>{
  const fs=require("node:fs");
  const version=fs.readFileSync(__dirname+"/../VERSION","utf8").trim();
  const html=fs.readFileSync(__dirname+"/../ex30-reader.html","utf8");
  assert.ok(html.includes('id="readerVersion" aria-label="Uygulama sürümü">'+version+'</span>'));
  assert.ok(!html.includes("__READER_VERSION__"));
});
