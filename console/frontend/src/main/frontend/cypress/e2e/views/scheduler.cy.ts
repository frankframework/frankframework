describe('Scheduler', () => {
  beforeEach(() => {
    cy.visit('/#/scheduler');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Scheduler').assertCompliance();
  });
});
