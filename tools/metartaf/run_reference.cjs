// Runs every case in a cases file through the TypeScript parser and writes the results.
const fs = require("fs");
const lib = require(process.argv[2]);
const cases = JSON.parse(fs.readFileSync(process.argv[3], "utf8"));
const locales = { en: lib.en, de: lib.de, fr: lib.fr };

function run(c) {
  const opts = { locale: locales[c.locale || "en"] };
  if (c.issued) opts.issued = new Date(c.issued);
  switch (c.op) {
    case "metar": return lib.parseMetar(c.input, opts);
    case "taf": return lib.parseTAF(c.input, opts);
    case "remark": return new lib.RemarkParser(opts.locale).parse(c.input);
    case "weather": return new lib.MetarParser(opts.locale).parseWeatherCondition(c.input) ?? null;
    case "forecast": {
      const f = lib.parseTAFAsForecast(c.input, opts);
      const composites = [];
      for (let t = f.start.getTime(); t < f.end.getTime(); t += 3 * 3600e3) {
        try { composites.push(lib.getCompositeForecastForDate(new Date(t), f)); }
        catch (e) { composites.push({ error: e.name }); }
      }
      return { forecast: f, composites };
    }
  }
  throw new Error("bad op " + c.op);
}
const out = cases.map((c) => {
  try { return { result: run(c) }; }
  catch (e) { return { error: e.name || "Error" }; }
});
fs.writeFileSync(process.argv[4], JSON.stringify(out));
const errs = out.filter((o) => o.error).length;
console.log(`${out.length} cases, ${errs} threw`);
