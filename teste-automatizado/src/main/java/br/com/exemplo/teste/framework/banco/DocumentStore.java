package br.com.exemplo.teste.framework.banco;

import org.bson.Document;

import java.util.Optional;

/** Leitura (e limpeza) do banco da aplicação testada, sob demanda. */
public interface DocumentStore {

    Optional<Document> findById(String collection, Object id);

    void deleteById(String collection, Object id);
}
