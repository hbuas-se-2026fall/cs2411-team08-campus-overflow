export default async ({ slidep, fs }) => {
  const deck = await slidep.open('D1-答辩演示文稿.pptx');
  const names = ['13.slide', '14.slide'];
  for (const name of names) {
    const { pageIndex, slideCount } = await deck.page.append({ dslFile: 'slides/' + name });
    const receipt = JSON.stringify({ source: name, pageIndex, slideCount });
    fs.appendFileSync('write-progress.jsonl', receipt + '\n');
    console.log(receipt);
  }
  return { written: names.length };
};
