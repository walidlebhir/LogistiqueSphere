"""Corrige les dossiers marqués « Publié » alors que LogiSphere a refusé la publication.

Avant la 19.0.1.0.1, le bouton « Publier sur la marketplace » passait le dossier à « Publié » avant la réponse de
Spring Boot. Si le dernier appel de publication n'a pas abouti, le dossier revient à « Non publié ».
"""


def migrate(cr, version):
    cr.execute("""
        UPDATE logiflow_carrier_dossier d
           SET marketplace_status = 'none'
         WHERE d.marketplace_status = 'published'
           AND NOT EXISTS (SELECT 1 FROM logiflow_integration_job j
                            WHERE j.dossier_id = d.id AND j.job_type = 'publish' AND j.state = 'done')
    """)
