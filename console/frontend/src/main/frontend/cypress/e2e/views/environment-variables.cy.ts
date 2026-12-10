const environmentVariables = {
  'Application Constants': {
    Global: {
      'test.property': 'xyz\n)(*&^%$#\\@abc',
    },
  },
};

describe('Environment Variables page', () => {
  beforeEach(() => {
    cy.intercept('**/api/environmentvariables', {
      statusCode: 200,
      body: environmentVariables,
    });
    cy.visit('/#/environment-variables');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Environment Variables').assertCompliance();
  });

  it('Check that whitespaces are displayed properly', () => {
    cy.get('[data-cy="env-vars__global-table"] [data-cy=global-table__key]').eq(0).should('have.text', 'test.property');
    cy.get('[data-cy="env-vars__global-table"] [data-cy=global-table__value]')
      .eq(0)
      .should('have.text', String.raw`xyz\n)(*&^%$#\\@abc`);
  });
});
