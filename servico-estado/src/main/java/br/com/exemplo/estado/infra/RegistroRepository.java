package br.com.exemplo.estado.infra;

import br.com.exemplo.estado.config.AppProperties;
import br.com.exemplo.estado.dominio.Processamento;
import br.com.exemplo.estado.dominio.Registro;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Usa MongoTemplate para a collection ser definida por variável de ambiente. */
@Repository
public class RegistroRepository {

    private final MongoTemplate mongo;
    private final String collection;

    public RegistroRepository(MongoTemplate mongo, AppProperties props) {
        this.mongo = mongo;
        this.collection = props.mongoCollection();
    }

    public Optional<Registro> buscar(String id) {
        return Optional.ofNullable(mongo.findById(id, Registro.class, collection));
    }

    public void salvar(Registro registro) {
        mongo.save(registro, collection);
    }

    /** $push atômico: não sobrescreve o documento e não cria registro se ele não existir. */
    public void registrarProcessamento(String id, Processamento processamento) {
        mongo.updateFirst(Query.query(Criteria.where("_id").is(id)),
                new Update().push("processamentos", processamento), collection);
    }
}
