export default async ({ slidep, fs }) => {
  const deck = await slidep.open('diagrams.pptx');
  for (const name of ['er.slide', 'sequence-accept.slide', 'sequence-ai.slide']) {
    const { pageIndex, slideCount } = await deck.page.append({ dslFile: name });
    console.log(JSON.stringify({ source: name, pageIndex, slideCount }));
  }
  return { written: 3 };
};
