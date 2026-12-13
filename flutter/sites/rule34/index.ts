import { createDapiSite } from '../packages/dapi-core/index';

export = createDapiSite({
  uuid: 'ptilo.site.rule34',
  name: 'Rule34',
  sourceId: 'rule34',
  version: '1.0.0',
  describe: 'Rule34 DAPI site adapter',
  safeRatingToken: 'safe',
  supportsAutocomplete: true,
});
