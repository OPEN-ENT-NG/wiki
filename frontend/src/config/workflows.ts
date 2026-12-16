export const workflows = {
  view: 'net.atos.entng.wiki.controllers.WikiController|view',
  list: 'net.atos.entng.wiki.controllers.WikiController|list',
  create: 'net.atos.entng.wiki.controllers.WikiController|createWiki',
  publish: 'net.atos.entng.wiki.controllers.WikiController|publish',
  print: 'net.atos.entng.wiki.controllers.WikiController|print',
  generate: 'net.atos.entng.wiki.controllers.WikiController|generateWiki',
  importPDF: 'net.atos.entng.wiki.controllers.WikiController|generateFromPdf',
  generateSequence:
    'net.atos.entng.wiki.controllers.WikiController|generateSequence',
};

export const rights = {
  read: {
    right: 'net-atos-entng-wiki-controllers-WikiController|retrieve',
  },
  contrib: {
    right: 'net-atos-entng-wiki-controllers-WikiController|update',
  },
  manage: {
    right: 'net-atos-entng-wiki-controllers-WikiController|delete',
  },
};
