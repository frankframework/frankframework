import { defineConfig } from 'cypress';
// @ts-expect-error no types
import accessibilityChecker from 'cypress-accessibility-checker/plugin';
// @ts-expect-error node:fs is a Node module
import * as fs from 'node:fs';

export default defineConfig({
  video: true,
  e2e: {
    experimentalStudio: true,
    defaultCommandTimeout: 10_000,
    baseUrl: 'http://localhost:4200',
    specPattern: 'e2e/**/*.cy.{js,jsx,ts,tsx}',
    supportFile: 'support/e2e.ts',
    reporter: 'cypress-multi-reporters',
    reporterOptions: {
      configFile: 'reporter-config.json',
    },
    videosFolder: 'test-results/videos',
    screenshotsFolder: 'test-results/screenshot',
    viewportWidth: 1920,
    viewportHeight: 1080,
    setupNodeEvents(on, _config) {
      on('task', {
        accessibilityChecker: accessibilityChecker,
      });
      on('after:spec', (_spec, results) => {
        if (!(results && results.video)) return;
        const failures = results.tests.some((test) => test.attempts.some((attempt) => attempt.state === 'failed'));
        if (!failures) {
          fs.unlinkSync(results.video);
        }
      });
    },
  },
});
