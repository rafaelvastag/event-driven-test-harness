package br.com.exemplo.cucumber.support.banco;

import org.bson.Document;

import java.util.Optional;

/** Leitura (e limpeza) do banco da aplicação testada, sob demanda. */
public interface DocumentStore {

    Optional<Document> findById(String collection, Object id);

    void deleteById(String collection, Object id);
}
