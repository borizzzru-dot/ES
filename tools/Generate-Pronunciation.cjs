// Convert American English CMUdict pronunciations to IPA.
const fs = require('node:fs');
const path = require('node:path');
const assets = path.join(__dirname, '../app/src/main/assets');
const dictionary = new Map(fs.readFileSync(process.argv[2], 'utf8').split(/\r?\n/)
  .filter(line => /^[a-z]/.test(line)).map(line => line.split(' #')[0].split(/\s+/))
  .map(([word, ...sounds]) => [word, sounds]));
const ipa = {
  AA:'ɑ', AE:'æ', AH:'ʌ', AO:'ɔ', AW:'aʊ', AY:'aɪ', EH:'ɛ', ER:'ɝ', EY:'eɪ', IH:'ɪ', IY:'i',
  OW:'oʊ', OY:'ɔɪ', UH:'ʊ', UW:'u', B:'b', CH:'tʃ', D:'d', DH:'ð', F:'f', G:'ɡ', HH:'h',
  JH:'dʒ', K:'k', L:'l', M:'m', N:'n', NG:'ŋ', P:'p', R:'ɹ', S:'s', SH:'ʃ', T:'t',
  TH:'θ', V:'v', W:'w', Y:'j', Z:'z', ZH:'ʒ',
};
const overrides = { read: 'R IY1 D', close: 'K L OW1 Z', reuse: 'R IY0 Y UW1 Z' };
function transcribe(word) {
  const sounds = overrides[word]?.split(' ') ?? dictionary.get(word);
  if (!sounds?.length) throw Error('No pronunciation for ' + word);
  const vowels = sounds.map((sound, index) => /[012]$/.test(sound) ? index : -1).filter(index => index >= 0);
  const stress = new Map();
  if (vowels.length > 1) vowels.forEach((index, i) => {
    const mark = sounds[index].at(-1);
    if (mark === '0') return;
    const onset = i === 0 ? 0 : Math.max(vowels[i - 1] + 1, index - 1);
    stress.set(onset, mark === '1' ? 'ˈ' : 'ˌ');
  });
  return sounds.map((sound,i) => (stress.get(i) ?? '') +
    (sound === 'AH0' ? 'ə' : sound === 'ER0' ? 'ɚ' : ipa[sound.replace(/[012]/, '')])).join('');
}
const counts = {};
const rows = [];
for (const line of fs.readFileSync(path.join(assets,'course.txt'),'utf8').split(/\r?\n/)) {
  if (!line || line.startsWith('#')) continue;
  const [grade,,,entries,phrase] = line.split('|');
  counts[grade] = (counts[grade] ?? 0) + 1;
  const id = `g${grade}_${counts[grade]}`;
  const append = (key, value) => {
    const words = value.toLowerCase().match(/[a-z']+/g);
    rows.push(`${key}\t${words.map(transcribe).join(' ')}`);
  };
  entries.split(';').forEach((entry,i) => append(`${id}_${i+1}`, entry.trim().split('~')[0]));
  append(`${id}_phrase`, phrase);
}
fs.writeFileSync(path.join(assets,'pronunciation.tsv'), rows.join('\n')+'\n');
