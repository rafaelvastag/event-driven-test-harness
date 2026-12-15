package br.com.exemplo.cucumber.support.banco;

import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class MongoDocumentStore implements DocumentStore {

    private final MongoTemplate mongo;

    public MongoDocumentStore(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public Optional<Document> findById(String collection, Object id) {
        return Optional.ofNullable(mongo.findById(id, Document.class, collection));
    }

    @Override
    public void deleteById(String collection, Object id) {
        mongo.remove(Query.query(Criteria.where("_id").is(id)), collection);
    }
}
