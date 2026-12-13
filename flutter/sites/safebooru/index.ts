import { createDapiSite } from '../packages/dapi-core/index';

export = createDapiSite({
  uuid: 'ptilo.site.safebooru',
  name: 'Safebooru',
  sourceId: 'safebooru',
  version: '1.0.0',
  describe: 'Safebooru DAPI site adapter',
  safeRatingToken: 'safe',
  supportsAutocomplete: true,
});
