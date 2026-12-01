// Kaynak HTML içindeki fonksiyonları (kopyalamadan) çıkarıp çalıştırmak için küçük yardımcı
const fs = require("fs"), path = require("path");
const read = f => fs.readFileSync(path.join(__dirname, "..", "src", f), "utf8");
// "function ad(" ya da "const ad =" ile başlayan tanımı, ilk satırdaki girintiye göre bitişine kadar alır
function grab(src, name){
  let i = src.search(new RegExp("^(?:(?:async )?function " + name + "\\(|const " + name + " *=)", "m"));
  if (i < 0) return null;
  // tek satırlık tanım (parantezleri satır içinde kapanan) → o satır
  const eol = src.indexOf("\n", i), line = src.slice(i, eol < 0 ? src.length : eol);
  const bal = t => [...t].reduce((d, c) => d + (c === "{") - (c === "}"), 0);
  if (bal(line) === 0 && /;\s*(\/\/.*)?$/.test(line)) return line.replace(/^const /, "var ");
  let depth = 0, j = i, started = false;
  for (; j < src.length; j++){ const c = src[j]; if (c === "{"){ depth++; started = true; } else if (c === "}"){ depth--; if (started && depth === 0) break; } }
  return src.slice(i, j + 1).replace(/^const /, "var ");
}
// extra: prelude'da tanımlanan ve teste geri verilecek adlar (küresel değişken kullanmadan durum okumak/yazmak için)
function load(file, names, prelude = "", extra = []){
  const src = read(file), parts = names.map(n => { const g = grab(src, n); if (!g) throw new Error(n + " bulunamadı"); return g; });
  return new Function(prelude + "\n" + parts.join(";\n") + ";\nreturn {" + names.concat(extra).join(",") + "};")();
}
// İlk kullanımda yükler: eksik bir fonksiyon yalnızca onu kullanan testi düşürür, bütün dosyayı değil
const lazy = f => { let v; return new Proxy({}, { get: (_, k) => (v ??= f())[k] }); };
module.exports = { load, read, lazy };
