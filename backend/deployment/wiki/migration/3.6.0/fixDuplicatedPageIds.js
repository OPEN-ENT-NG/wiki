// PEDAGO-4415: wikis imported before the fix share page ids with their source wiki.
// For each duplicated page id, the oldest wiki (earliest "created") keeps it,
// every other wiki gets a new id. Links are rewritten only inside the remapped wiki.
// Run with DRY_RUN = true first: it prints what would be done and writes nothing.
var DRY_RUN = true;

function replaceAll(str, remap) {
  Object.keys(remap).forEach(function (oldId) {
    str = str.split(oldId).join(remap[oldId]);
  });
  return str;
}

// 1. Find duplicated page ids
var duplicates = db.wiki.aggregate(
  [
    { $project: { created: 1, pageIds: "$pages._id" } },
    { $unwind: "$pageIds" },
    { $group: { _id: "$pageIds", wikis: { $addToSet: { id: "$_id", created: "$created" } } } },
    { $match: { "wikis.1": { $exists: true } } },
  ],
  { allowDiskUse: true }
).toArray();

// 2. Build the remap: wikiId -> { oldPageId: newPageId }
var remap = {};
duplicates.forEach(function (dup) {
  // Tie-break on wiki id: same "created" must always elect the same wiki for all its pages
  dup.wikis.sort(function (a, b) {
    return a.created - b.created || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0);
  });
  dup.wikis.slice(1).forEach(function (wiki) {
    if (!remap[wiki.id]) {
      remap[wiki.id] = {};
    }
    remap[wiki.id][dup._id] = new ObjectId().toString();
  });
});

// 3. Apply it per wiki
var wikisRemapped = 0;
var pagesRemapped = 0;
var revisionsUpdated = 0;
var wikisSkipped = [];

Object.keys(remap).forEach(function (wikiId) {
  var pageRemap = remap[wikiId];
  var wiki = db.wiki.findOne({ _id: wikiId }, { pages: 1, index: 1, modified: 1 });
  if (!wiki) {
    wikisSkipped.push(wikiId + " (not found)");
    return;
  }

  wiki.pages.forEach(function (page) {
    if (pageRemap[page._id]) {
      page._id = pageRemap[page._id];
    }
    if (page.parentId && pageRemap[page.parentId]) {
      page.parentId = pageRemap[page.parentId];
    }
    if (typeof page.content === "string") {
      page.content = replaceAll(page.content, pageRemap);
    }
    if (typeof page.oldContent === "string") {
      page.oldContent = replaceAll(page.oldContent, pageRemap);
    }
    if (page.jsonContent) {
      page.jsonContent = JSON.parse(replaceAll(JSON.stringify(page.jsonContent), pageRemap));
    }
  });
  var index = wiki.index && pageRemap[wiki.index] ? pageRemap[wiki.index] : wiki.index;

  print("wiki " + wikiId + ": " + JSON.stringify(pageRemap));

  if (DRY_RUN) {
    wikisRemapped++;
    pagesRemapped += Object.keys(pageRemap).length;
    Object.keys(pageRemap).forEach(function (oldId) {
      revisionsUpdated += db.wikiRevisions.countDocuments({ wikiId: wikiId, pageId: oldId });
    });
    return;
  }

  var set = { pages: wiki.pages };
  if (index !== undefined) {
    set.index = index;
  }
  // Optimistic lock on "modified": skip the wiki if it was edited meanwhile
  var result = db.wiki.updateOne(
    { _id: wikiId, modified: wiki.modified === undefined ? null : wiki.modified },
    { $set: set }
  );
  if (result.matchedCount === 0) {
    wikisSkipped.push(wikiId + " (modified concurrently, rerun the script)");
    return;
  }
  wikisRemapped++;
  pagesRemapped += Object.keys(pageRemap).length;
  Object.keys(pageRemap).forEach(function (oldId) {
    revisionsUpdated += db.wikiRevisions.updateMany(
      { wikiId: wikiId, pageId: oldId },
      { $set: { pageId: pageRemap[oldId] } }
    ).modifiedCount;
  });
});

// 4. Summary
var verb = DRY_RUN ? "would be " : "";
print("DRY_RUN: " + DRY_RUN);
print("Duplicated page ids: " + duplicates.length);
print("Wikis " + verb + "remapped: " + wikisRemapped);
print("Pages " + verb + "remapped: " + pagesRemapped);
print("Revisions " + verb + "updated: " + revisionsUpdated);
print("Wikis skipped: " + wikisSkipped.length);
wikisSkipped.forEach(function (w) {
  print("  " + w);
});
