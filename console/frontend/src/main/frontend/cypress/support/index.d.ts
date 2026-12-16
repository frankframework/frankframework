declare namespace Cypress {
  // eslint-disable-next-line @typescript-eslint/consistent-type-definitions -- interface required for Cypress declaration merging
  interface Chainable {
    setMonacoValue(value: string, modelIndex?: number): Chainable<void>;

    // cypress-accessibility-checker
    getCompliance(label: string): Chainable<unknown>;
    getCompliance(cy: Chainable, label: string): Chainable<unknown>;
    assertCompliance(failOnError?: boolean): Chainable<void>;
    getDiffResults(label: string): unknown;
    getBaseline(label: string): Chainable<unknown>;
    diffResultsWithExpected(label: string): unknown;
    stringifyResults(label: string): string;
    getACheckerConfig(): string;
    getSimulation(label: string): unknown;
  }
}
