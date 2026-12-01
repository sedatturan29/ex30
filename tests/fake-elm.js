// Sahte ELM327: komut başına sıralı cevap senaryosu; "TIMEOUT" cevabı geç gelir ve waitLate ile alınır
function fakeElm(script, late = {}){
  const sent = [], logs = [], calls = {};
  const next = (map, c) => { const a = map[c]; if (!a) return "OK"; const i = calls[c] = (calls[c] || 0); calls[c]++; return a[Math.min(i, a.length - 1)]; };
  let lastCmd = null;
  const io = {
    send: async (c) => { sent.push(c); lastCmd = c; return next(script, c); },
    waitLate: async () => { const r = late[lastCmd]; return r == null ? "" : r; },
    sleep: async () => {},
    log: s => logs.push(s),
  };
  return { io, sent, logs };
}
module.exports = { fakeElm };
