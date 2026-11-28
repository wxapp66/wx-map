// Bundles each locale file and prints {lang: {flattened.path: text}} as JSON.
import { buildSync } from "esbuild";
import { createRequire } from "module";
const require = createRequire(import.meta.url);
const [root, out] = process.argv.slice(2);
const langs = ["en", "de", "fr", "it", "pl", "zh-CN"];
const result = {};
for (const l of langs) {
  const r = buildSync({ entryPoints: [`${root}/src/locale/${l}.ts`], bundle: true, format: "cjs", platform: "node", write: false, tsconfig: `${root}/tsconfig.json` });
  const m = { exports: {} };
  new Function("module", "exports", "require", r.outputFiles[0].text)(m, m.exports, require);
  const obj = m.exports.default;
  const flat = {};
  (function walk(o, p) {
    for (const [k, v] of Object.entries(o)) {
      const key = p ? `${p}.${k}` : k;
      if (typeof v === "string") flat[key] = v;
      else if (v && typeof v === "object") walk(v, key);
    }
  })(obj, "");
  result[l] = flat;
}
(await import("fs")).writeFileSync(out, JSON.stringify(result, null, 1));
console.log(Object.fromEntries(Object.entries(result).map(([k, v]) => [k, Object.keys(v).length])));
