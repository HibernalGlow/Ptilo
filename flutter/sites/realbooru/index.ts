import { createDapiSite } from '../packages/dapi-core/index';

export = createDapiSite({
  uuid: 'ptilo.site.realbooru',
  name: 'Realbooru',
  sourceId: 'realbooru',
  version: '1.0.0',
  describe: 'Realbooru DAPI site adapter',
  safeRatingToken: 'safe',
  supportsAutocomplete: false,
});
