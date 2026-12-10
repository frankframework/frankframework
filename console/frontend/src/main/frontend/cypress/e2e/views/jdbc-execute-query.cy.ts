describe('JDBC Execute Query', () => {
  beforeEach(() => {
    cy.visit('/#/jdbc/execute-query');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('JDBC Execute Query').assertCompliance();
  });
});
